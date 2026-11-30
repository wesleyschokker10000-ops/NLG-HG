package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.arena.BlockPos;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/**
 * Bevoorrading uit de lucht: een kist zakt langzaam naar beneden op een willekeurige plek
 * binnen de border, met een lichtstraal erboven tot iemand hem openmaakt.
 * Hoort bij één {@link Game}; alles draait op de main thread.
 */
final class Airdrops {

    private static final int MAX_FALL_PULSES = 4 * 30;

    private static final class Drop {
        private final int x;
        private final int z;
        private final int groundY;
        private FallingBlock falling;
        private int pulses;
        private BlockPos chest;
        private boolean claimed;

        private Drop(int x, int z, int groundY) {
            this.x = x;
            this.z = z;
            this.groundY = groundY;
        }
    }

    private final Game game;
    private final List<Drop> drops = new ArrayList<>();

    Airdrops(Game game) {
        this.game = game;
    }

    private PluginConfig.Airdrops settings() {
        return game.settings().airdrops();
    }

    void reset() {
        for (Drop drop : drops) {
            if (drop.falling != null && drop.falling.isValid()) {
                drop.falling.remove();
            }
        }
        drops.clear();
    }

    /** Laat een nieuwe kist vallen (vanuit het schema van de ronde). */
    void spawn() {
        World world = game.world();
        if (world == null || !settings().enabled()) {
            return;
        }
        Location center = game.arena().center().toLocation(world);
        int size = game.border().size() > 0 ? game.border().size() : game.arena().borderSize();
        double radius = Math.max(4, size / 2.0 - 8);
        Block ground = null;
        for (int attempt = 0; attempt < 20 && ground == null; attempt++) {
            double angle = game.random().nextDouble() * Math.PI * 2;
            double distance = Math.sqrt(game.random().nextDouble()) * radius;
            int x = (int) Math.floor(center.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(center.getZ() + Math.sin(angle) * distance);
            // liever een plek waar de chunk al geladen is; na 10 pogingen maakt het niet meer uit
            if (attempt < 10 && !world.isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }
            Block top = world.getHighestBlockAt(x, z);
            if (top.isLiquid() || top.getType() == Material.CHEST || top.getY() <= world.getMinHeight()) {
                continue;
            }
            ground = top.getRelative(0, 1, 0);
        }
        if (ground == null) {
            return;
        }
        Drop drop = new Drop(ground.getX(), ground.getZ(), ground.getY());
        Location start = new Location(world, drop.x + 0.5, drop.groundY + settings().fallHeight(), drop.z + 0.5);
        drop.falling = world.spawn(start, FallingBlock.class, block -> {
            block.setBlockData(Material.CHEST.createBlockData());
            block.setGravity(false);
            block.setDropItem(false);
            block.setCancelDrop(true);
            block.setHurtEntities(false);
            block.setVelocity(new Vector(0, -0.35, 0));
        });
        drops.add(drop);
        List<Player> online = game.onlinePlayers();
        game.herald().broadcast(online, "airdrop.incoming",
                Placeholder.unparsed("x", String.valueOf(drop.x)), Placeholder.unparsed("z", String.valueOf(drop.z)));
        game.services().sounds().play(online, SoundPalette.Cue.REFILL);
    }

    /** Elke 5 ticks: kisten laten zakken, laten landen en de lichtstraal tekenen. */
    void pulse(int pulse) {
        World world = game.world();
        if (world == null || drops.isEmpty()) {
            return;
        }
        for (Drop drop : drops) {
            if (drop.chest == null) {
                fall(world, drop);
            } else if (!drop.claimed && pulse % 2 == 0) {
                beam(world, drop);
            }
        }
    }

    private void fall(World world, Drop drop) {
        drop.pulses++;
        FallingBlock falling = drop.falling;
        boolean valid = falling != null && falling.isValid();
        if (valid && falling.getLocation().getY() > drop.groundY + 0.3 && drop.pulses < MAX_FALL_PULSES) {
            falling.setVelocity(new Vector(0, -0.35, 0));
            world.spawnParticle(Particle.CLOUD, falling.getLocation().add(0, 1.2, 0), 4, 0.3, 0.1, 0.3, 0.01);
            return;
        }
        if (valid) {
            falling.remove();
        }
        land(world, drop);
    }

    private void land(World world, Drop drop) {
        Block block = world.getBlockAt(drop.x, drop.groundY, drop.z);
        for (int up = 0; up < 6 && !block.isPassable(); up++) {
            block = block.getRelative(0, 1, 0);
        }
        block.setType(Material.CHEST, false);
        drop.chest = BlockPos.of(block);
        if (block.getState(false) instanceof Chest chest) {
            String tier = game.loot().hasTier(settings().tier()) ? settings().tier() : "schatkamer";
            game.loot().fill(chest.getBlockInventory(), tier, game.random());
        }
        Location location = block.getLocation().add(0.5, 1, 0.5);
        world.spawnParticle(Particle.EXPLOSION, location, 1);
        world.playSound(location, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1.4f);
        game.services().effects().firework(location, null);
        game.herald().broadcast(game.onlinePlayers(), "airdrop.landed",
                Placeholder.unparsed("x", String.valueOf(block.getX())), Placeholder.unparsed("z", String.valueOf(block.getZ())));
    }

    private void beam(World world, Drop drop) {
        double x = drop.chest.x() + 0.5;
        double z = drop.chest.z() + 0.5;
        for (double y = drop.chest.y() + 1; y < drop.chest.y() + 30; y += 1.5) {
            world.spawnParticle(Particle.END_ROD, x, y, z, 1, 0.05, 0.2, 0.05, 0);
        }
    }

    /** @return true als dit een nog niet geopende airdrop was */
    boolean opened(Player player, BlockPos pos) {
        for (Drop drop : drops) {
            if (!drop.claimed && pos.equals(drop.chest)) {
                drop.claimed = true;
                game.herald().broadcast(game.onlinePlayers(), "airdrop.claimed", Placeholder.unparsed("player", player.getName()));
                return true;
            }
        }
        return false;
    }
}
