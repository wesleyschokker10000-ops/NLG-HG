package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.loot.WeightedPicker;
import nl.kingdomserver.hungergames.special.SpecialItems;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.Map;

/**
 * Wat er gebeurt als een gelukskist opengaat: iets goeds, iets grappigs of iets gemeens.
 * De gewichten staan in config.yml onder specials.lucky-block.outcomes.
 */
final class LuckyBlocks {

    private static final List<SpecialItems.Type> SPECIAL_PRIZES = List.of(SpecialItems.Type.SPRINGLAARZEN,
            SpecialItems.Type.ROOKBOM, SpecialItems.Type.ENTERHAAK, SpecialItems.Type.HOORN, SpecialItems.Type.GELUKSBLOK);

    private final Game game;

    LuckyBlocks(Game game) {
        this.game = game;
    }

    void open(Player player, Location at) {
        WeightedPicker<String> picker = new WeightedPicker<>();
        for (Map.Entry<String, Integer> entry : game.settings().specials().luckyOutcomes().entrySet()) {
            picker.add(entry.getKey(), entry.getValue());
        }
        if (picker.isEmpty()) {
            return;
        }
        String outcome = picker.pick(game.random());
        World world = at.getWorld();
        if ("zombies".equals(outcome) && world.getDifficulty() == Difficulty.PEACEFUL) {
            outcome = "lightning";
        }
        if ("anvil".equals(outcome) && freeAbove(player) < 3) {
            outcome = "lightning";
        }
        world.spawnParticle(Particle.HAPPY_VILLAGER, at, 20, 0.4, 0.4, 0.4, 0);
        switch (outcome) {
            case "loot" -> {
                for (ItemStack item : game.loot().roll("gelukskist", game.random())) {
                    world.dropItemNaturally(at, item);
                }
            }
            case "special" -> world.dropItemNaturally(at,
                    game.services().specials().create(SPECIAL_PRIZES.get(game.random().nextInt(SPECIAL_PRIZES.size()))));
            case "golden-apples" -> world.dropItemNaturally(at, ItemStack.of(Material.GOLDEN_APPLE, 2));
            case "heal" -> {
                AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
                player.setHealth(max == null ? 20.0 : max.getValue());
                player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 30 * 20, 1));
            }
            case "chickens" -> {
                for (int i = 0; i < 6; i++) {
                    world.spawn(at, Chicken.class, chicken -> chicken.setVelocity(randomPush(0.4)));
                }
            }
            case "fireworks" -> {
                for (int i = 0; i < 3; i++) {
                    game.services().effects().firework(at.clone().add(randomPush(2)), null);
                }
            }
            case "lightning" -> {
                world.strikeLightningEffect(player.getLocation());
                player.damage(4.0);
            }
            case "poison" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 5 * 20, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 6 * 20, 0));
            }
            case "zombies" -> {
                for (int i = 0; i < 2; i++) {
                    world.spawn(at, Zombie.class, zombie -> {
                        zombie.setShouldBurnInDay(false);
                        zombie.setAdult();
                        zombie.getEquipment().setHelmet(ItemStack.of(Material.LEATHER_HELMET));
                        zombie.getEquipment().setHelmetDropChance(0f);
                        zombie.setTarget(player);
                    });
                }
            }
            case "tnt" -> world.spawn(at, TNTPrimed.class, tnt -> tnt.setFuseTicks(40));
            case "launch" -> player.setVelocity(new Vector(0, 1.8, 0));
            case "anvil" -> dropAnvil(player);
            default -> {
                // onbekende uitkomsten worden al bij het laden van de config overgeslagen
            }
        }
        boolean mean = List.of("lightning", "poison", "zombies", "tnt", "launch", "anvil").contains(outcome);
        world.playSound(at, mean ? Sound.ENTITY_WITCH_CELEBRATE : Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        game.services().herald().send(player, "lucky." + outcome, Placeholder.unparsed("player", player.getName()));
    }

    /** Hoeveel lege blokken er boven het hoofd van de speler zijn (maximaal 8). */
    private static int freeAbove(Player player) {
        Location head = player.getEyeLocation();
        int free = 0;
        for (int dy = 1; dy <= 8; dy++) {
            if (!head.clone().add(0, dy, 0).getBlock().isPassable()) {
                break;
            }
            free++;
        }
        return free;
    }

    /** Laat een aambeeld vallen vanaf het hoogste vrije punt boven de speler (zo valt het altijd zichtbaar). */
    private static void dropAnvil(Player player) {
        int height = freeAbove(player);
        Location from = player.getEyeLocation().add(0, height, 0);
        from.setX(from.getBlockX() + 0.5);
        from.setZ(from.getBlockZ() + 0.5);
        player.getWorld().spawn(from, FallingBlock.class, block -> {
            block.setBlockData(Material.ANVIL.createBlockData());
            block.setHurtEntities(true);
            block.setDamagePerBlock(2f);
            block.setMaxDamage(8);
            block.setDropItem(false);
            block.setCancelDrop(true);
        });
    }

    private Vector randomPush(double strength) {
        return new Vector(game.random().nextDouble() - 0.5, 0.5, game.random().nextDouble() - 0.5).multiply(strength);
    }
}
