package nl.kingdomserver.hungergames.theme;

import net.kyori.adventure.text.format.TextColor;
import nl.kingdomserver.hungergames.config.ConfigIssues;
import nl.kingdomserver.hungergames.config.PluginConfig;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Visuele effecten: vuurwerk in huisstijlkleuren, bliksem zonder schade,
 * vaandel-partikels rond pedestals en markeringen tijdens de setup.
 */
public final class EffectPalette {

    private final NamespacedKey ceremonialKey;
    private volatile List<Color> fireworkColors = List.of(Color.fromRGB(0xD4A017), Color.fromRGB(0x8B0000), Color.fromRGB(0xF1E3C6));
    private volatile boolean pedestalParticles = true;

    public EffectPalette(Plugin plugin) {
        this.ceremonialKey = new NamespacedKey(plugin, "ceremonial");
    }

    public void update(PluginConfig.Effects effects, ConfigIssues issues) {
        List<Color> colors = new ArrayList<>();
        for (String hex : effects.fireworkColors()) {
            Color color = parseColor(hex);
            if (color == null) {
                issues.warn("config.yml", "effects.firework-colors", "ongeldige kleur '" + hex + "'.");
            } else {
                colors.add(color);
            }
        }
        if (!colors.isEmpty()) {
            this.fireworkColors = List.copyOf(colors);
        }
        this.pedestalParticles = effects.pedestalParticles();
    }

    public static Color parseColor(String hex) {
        if (hex == null) {
            return null;
        }
        TextColor color = TextColor.fromHexString(hex.trim());
        return color == null ? null : Color.fromRGB(color.value());
    }

    public List<Color> fireworkColors() {
        return fireworkColors;
    }

    /** Vuurwerk dat geen schade doet (gemarkeerd zodat de listener schade annuleert). */
    public void firework(Location location, List<Color> colors) {
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        List<Color> palette = colors == null || colors.isEmpty() ? fireworkColors : colors;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        FireworkEffect.Type[] types = {FireworkEffect.Type.BALL_LARGE, FireworkEffect.Type.STAR, FireworkEffect.Type.BURST};
        FireworkEffect effect = FireworkEffect.builder()
                .with(types[random.nextInt(types.length)])
                .withColor(palette)
                .withFade(Color.WHITE)
                .flicker(random.nextBoolean())
                .trail(true)
                .build();
        Location spawn = location.clone().add(random.nextDouble(-1.5, 1.5), 0.5, random.nextDouble(-1.5, 1.5));
        world.spawn(spawn, Firework.class, firework -> {
            FireworkMeta meta = firework.getFireworkMeta();
            meta.addEffect(effect);
            meta.setPower(1);
            firework.setFireworkMeta(meta);
            firework.getPersistentDataContainer().set(ceremonialKey, PersistentDataType.BYTE, (byte) 1);
        });
    }

    public boolean isCeremonial(Entity entity) {
        return entity instanceof Firework && entity.getPersistentDataContainer().has(ceremonialKey, PersistentDataType.BYTE);
    }

    /** Bliksem als effect: geen schade, geen vuur. */
    public void lightning(Location location) {
        World world = location.getWorld();
        if (world != null) {
            world.strikeLightningEffect(location);
        }
    }

    /** Een kring van vaandelkleuren rond een pedestal. */
    public void pedestalRing(Location center, Color color, int tick) {
        if (!pedestalParticles) {
            return;
        }
        World world = center.getWorld();
        if (world == null) {
            return;
        }
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.1f);
        double offset = (tick % 20) * (Math.PI / 10);
        for (int i = 0; i < 8; i++) {
            double angle = offset + i * (Math.PI / 4);
            Location point = center.clone().add(Math.cos(angle) * 0.9, 0.15, Math.sin(angle) * 0.9);
            world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
        }
    }

    /** Een zuil van partikels die alleen deze speler ziet (setup-markering). */
    public void marker(Player viewer, Location location, Color color, double height) {
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.3f);
        for (double y = 0; y <= height; y += 0.4) {
            viewer.spawnParticle(Particle.DUST, location.clone().add(0, y, 0), 1, 0, 0, 0, 0, dust);
        }
    }
}
