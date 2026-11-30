package nl.kingdomserver.hungergames.listener;

import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.command.Permissions;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.game.GameState;
import nl.kingdomserver.hungergames.game.Tribute;
import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Beschermt het toernooiveld: alleen blokken op de whitelist mogen gebroken of geplaatst worden,
 * en alleen door levende strijders tijdens de strijd. Wachtende strijders raken de
 * hoofdwereld niet aan.
 */
public final class ProtectionListener implements Listener {

    private final ArenaManager arenas;
    private final Tasks tasks;

    public ProtectionListener(ArenaManager arenas, Tasks tasks) {
        this.arenas = arenas;
        this.tasks = tasks;
    }

    private Optional<Game> gameAt(World world) {
        return arenas.gameByWorld(world);
    }

    private static boolean fighting(Game game) {
        GameState state = game.state();
        return state == GameState.GRACE || state == GameState.ACTIVE || state == GameState.DEATHMATCH;
    }

    /**
     * @return true als deze speler hier mag bouwen/breken (de whitelist wordt apart gecontroleerd)
     */
    private boolean mayModify(Player player, World world, Cancellable event) {
        Optional<Game> own = arenas.gameOf(player);
        Optional<Game> here = gameAt(world);
        if (own.isPresent() && here.map(game -> game != own.get()).orElse(true)) {
            // deelnemer buiten zijn eigen speelwereld (bijvoorbeeld in de Wachtzaal)
            event.setCancelled(true);
            return false;
        }
        if (here.isEmpty()) {
            return false;
        }
        Game game = here.get();
        Optional<Tribute> tribute = game.tribute(player.getUniqueId());
        if (tribute.isEmpty()) {
            if (!Permissions.has(player, Permissions.ADMIN)) {
                event.setCancelled(true);
            }
            return false;
        }
        if (!tribute.get().isAlive() || !fighting(game)) {
            event.setCancelled(true);
            return false;
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (mayModify(event.getPlayer(), block.getWorld(), event)) {
            Game game = gameAt(block.getWorld()).orElseThrow();
            if (!game.settings().protection().breakable().contains(block.getType())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (!mayModify(event.getPlayer(), block.getWorld(), event)) {
            return;
        }
        Game game = gameAt(block.getWorld()).orElseThrow();
        PluginConfig.Protection protection = game.settings().protection();
        if (!protection.placeable().contains(block.getType())) {
            event.setCancelled(true);
            return;
        }
        if (block.getType() == Material.TNT && protection.tntAutoIgnite()) {
            Player player = event.getPlayer();
            tasks.later(() -> {
                if (block.getType() == Material.TNT) {
                    block.setType(Material.AIR);
                    Location center = block.getLocation().add(0.5, 0, 0.5);
                    block.getWorld().spawn(center, TNTPrimed.class, tnt -> {
                        tnt.setSource(player);
                        tnt.setFuseTicks(protection.tntFuseTicks());
                    });
                }
            }, 1L);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        Optional<Game> game = gameAt(event.getBlock().getWorld());
        if (game.isEmpty()) {
            return;
        }
        PluginConfig.Protection protection = game.get().settings().protection();
        switch (event.getCause()) {
            case FLINT_AND_STEEL, FIREBALL -> {
                Player player = event.getPlayer();
                boolean allowed = player != null && protection.placeable().contains(Material.FIRE)
                        && game.get().tribute(player.getUniqueId()).map(Tribute::isAlive).orElse(false) && fighting(game.get());
                if (!allowed) {
                    event.setCancelled(true);
                }
            }
            case SPREAD, LAVA, LIGHTNING -> {
                if (!protection.fireSpread()) {
                    event.setCancelled(true);
                }
            }
            default -> event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        gameAt(event.getBlock().getWorld()).ifPresent(game -> {
            if (!game.settings().protection().breakable().contains(event.getBlock().getType())) {
                event.setCancelled(true);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        filterExplosion(event.getLocation().getWorld(), event.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        filterExplosion(event.getBlock().getWorld(), event.blockList());
    }

    private void filterExplosion(World world, List<Block> blocks) {
        gameAt(world).ifPresent(game -> {
            Set<Material> breakable = game.settings().protection().breakable();
            blocks.removeIf(block -> !breakable.contains(block.getType()));
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Block block = event.getBlockClicked().getRelative(event.getBlockFace());
        if (!mayModify(event.getPlayer(), block.getWorld(), event)) {
            return;
        }
        Material fluid = switch (event.getBucket()) {
            case WATER_BUCKET -> Material.WATER;
            case LAVA_BUCKET -> Material.LAVA;
            case POWDER_SNOW_BUCKET -> Material.POWDER_SNOW;
            default -> Material.AIR;
        };
        Game game = gameAt(block.getWorld()).orElseThrow();
        if (!game.settings().protection().placeable().contains(fluid)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        Block block = event.getBlockClicked();
        if (mayModify(event.getPlayer(), block.getWorld(), event)) {
            Game game = gameAt(block.getWorld()).orElseThrow();
            if (!game.settings().protection().breakable().contains(block.getType())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent event) {
        if (gameAt(event.getEntity().getWorld()).isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        if (gameAt(event.getRightClicked().getWorld()).isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChangeBlock(EntityChangeBlockEvent event) {
        if (!(event.getEntity() instanceof FallingBlock) && gameAt(event.getBlock().getWorld()).isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onTrample(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() == Action.PHYSICAL && block != null && block.getType() == Material.FARMLAND
                && gameAt(block.getWorld()).isPresent()) {
            event.setCancelled(true);
        }
    }
}
