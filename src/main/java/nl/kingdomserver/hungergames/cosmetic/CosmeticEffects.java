package nl.kingdomserver.hungergames.cosmetic;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Locale;

/**
 * Speelt cosmetische kill- en overwinningseffecten af uit de Lobby Winkel.
 */
public final class CosmeticEffects {

    private CosmeticEffects() {
    }

    public static void playKillEffect(CosmeticService cosmetics, Player killer, Location at) {
        if (cosmetics == null || killer == null || at == null || at.getWorld() == null) {
            return;
        }
        cosmetics.equipped(killer.getUniqueId(), CosmeticCategory.KILL_EFFECT).ifPresent(item -> {
            World world = at.getWorld();
            Location center = at.clone().add(0, 1.0, 0);
            switch (item.value().trim().toUpperCase(Locale.ROOT)) {
                case "LIGHTNING_BURST" -> {
                    world.spawnParticle(Particle.ELECTRIC_SPARK, center, 40, 0.8, 1.0, 0.8, 0.15);
                    world.playSound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.6f, 1.4f);
                }
                case "HEARTS" -> {
                    world.spawnParticle(Particle.HEART, center, 18, 0.7, 0.8, 0.7, 0.05);
                    world.playSound(center, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.3f);
                }
                case "SOUL_FLAME" -> {
                    world.spawnParticle(Particle.SOUL_FIRE_FLAME, center, 35, 0.6, 0.9, 0.6, 0.08);
                    world.playSound(center, Sound.PARTICLE_SOUL_ESCAPE, 1.2f, 0.9f);
                }
                case "GOLD_BURST" -> {
                    world.spawnParticle(Particle.TOTEM_OF_UNDYING, center, 40, 0.6, 0.8, 0.6, 0.25);
                    world.playSound(center, Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.2f);
                }
                case "DRAGON_BREATH" -> {
                    world.spawnParticle(Particle.DRAGON_BREATH, center, 45, 0.8, 0.8, 0.8, 0.08);
                    world.playSound(center, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.3f);
                }
                default -> world.spawnParticle(Particle.CRIT, center, 25, 0.6, 0.8, 0.6, 0.1);
            }
        });
        cosmetics.equipped(killer.getUniqueId(), CosmeticCategory.KILL_SOUND).ifPresent(soundItem -> {
            if (soundItem.value() != null && !soundItem.value().isBlank()) {
                at.getWorld().playSound(at, soundItem.value(), 1.0f, 1.0f);
            }
        });
    }

    /** Geeft het aangepaste kill-bericht (MiniMessage) van de killer terug, of null voor de standaardmelding. */
    public static String killMessageTemplate(CosmeticService cosmetics, Player killer) {
        if (cosmetics == null || killer == null) {
            return null;
        }
        return cosmetics.equipped(killer.getUniqueId(), CosmeticCategory.KILL_MESSAGE)
                .map(CosmeticRegistry.Item::value)
                .filter(v -> v != null && !v.isBlank())
                .orElse(null);
    }

    public static void playWinEffect(CosmeticService cosmetics, Player winner, int tick) {
        if (cosmetics == null || winner == null || !winner.isOnline()) {
            return;
        }
        cosmetics.equipped(winner.getUniqueId(), CosmeticCategory.WIN_EFFECT).ifPresent(item -> {
            Location loc = winner.getLocation();
            World world = loc.getWorld();
            switch (item.value().trim().toUpperCase(Locale.ROOT)) {
                case "ROYAL_FIREWORKS" -> {
                    world.spawnParticle(Particle.FIREWORK, loc.clone().add(0, 1.5, 0), 20, 0.9, 0.8, 0.9, 0.12);
                }
                case "GOLD_RAIN" -> {
                    world.spawnParticle(Particle.TOTEM_OF_UNDYING, loc.clone().add(0, 2.2, 0), 25, 1.0, 0.5, 1.0, 0.15);
                }
                case "RAINBOW_RING" -> {
                    float hue = (tick * 0.08f) % 1.0f;
                    int rgb = java.awt.Color.HSBtoRGB(hue, 0.95f, 1.0f) & 0xFFFFFF;
                    Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(rgb), 1.4f);
                    for (int i = 0; i < 12; i++) {
                        double angle = 2 * Math.PI * i / 12.0;
                        world.spawnParticle(Particle.DUST, loc.getX() + Math.cos(angle) * 1.4, loc.getY() + 0.3,
                                loc.getZ() + Math.sin(angle) * 1.4, 1, 0, 0, 0, 0, dust);
                    }
                }
                default -> world.spawnParticle(Particle.HAPPY_VILLAGER, loc.clone().add(0, 1.2, 0), 12, 0.8, 0.6, 0.8, 0.05);
            }
        });
    }
}
