package nl.kingdomserver.hungergames.cosmetic;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import nl.kingdomserver.hungergames.config.ConfigIssues;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Alle beschikbare cosmetics uit config.yml (chatkleuren, optionele prefixen, arrow trails, kill- en win-effecten).
 */
public final class CosmeticRegistry {

    public static final CosmeticRegistry EMPTY = new CosmeticRegistry(false, new EnumMap<>(CosmeticCategory.class));

    public record Item(CosmeticCategory category, String id, Component name, String value, Color dustColor,
                       Particle particle, boolean rainbow, Material icon, int price) {
        public boolean free() {
            return price <= 0;
        }
    }

    private final boolean enabled;
    private final Map<CosmeticCategory, Map<String, Item>> items;

    private CosmeticRegistry(boolean enabled, Map<CosmeticCategory, Map<String, Item>> items) {
        this.enabled = enabled;
        this.items = items;
    }

    public static CosmeticRegistry build(PluginConfig.Cosmetics config, Herald herald, ConfigIssues issues) {
        Map<CosmeticCategory, Map<String, Item>> byCategory = new EnumMap<>(CosmeticCategory.class);
        byCategory.put(CosmeticCategory.CHAT_COLOR, parseList(CosmeticCategory.CHAT_COLOR, config.chatColors(), herald, issues));
        byCategory.put(CosmeticCategory.PREFIX, parseList(CosmeticCategory.PREFIX, config.prefixes(), herald, issues));
        byCategory.put(CosmeticCategory.ARROW_TRAIL, parseList(CosmeticCategory.ARROW_TRAIL, config.arrowTrails(), herald, issues));
        byCategory.put(CosmeticCategory.KILL_EFFECT, parseList(CosmeticCategory.KILL_EFFECT, config.killEffects(), herald, issues));
        byCategory.put(CosmeticCategory.WIN_EFFECT, parseList(CosmeticCategory.WIN_EFFECT, config.winEffects(), herald, issues));
        byCategory.put(CosmeticCategory.TRIM_PATTERN, parseList(CosmeticCategory.TRIM_PATTERN, config.trimPatterns(), herald, issues));
        byCategory.put(CosmeticCategory.KILL_SOUND, parseList(CosmeticCategory.KILL_SOUND, config.killSounds(), herald, issues));
        byCategory.put(CosmeticCategory.KILL_MESSAGE, parseList(CosmeticCategory.KILL_MESSAGE, config.killMessages(), herald, issues));
        return new CosmeticRegistry(config.enabled(), byCategory);
    }

    public static org.bukkit.inventory.meta.trim.TrimPattern parseTrimPattern(String raw) {
        if (raw == null || raw.isBlank()) {
            return org.bukkit.inventory.meta.trim.TrimPattern.SENTRY;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "RIB" -> org.bukkit.inventory.meta.trim.TrimPattern.RIB;
            case "DUNE" -> org.bukkit.inventory.meta.trim.TrimPattern.DUNE;
            case "EYE" -> org.bukkit.inventory.meta.trim.TrimPattern.EYE;
            case "SPIRE" -> org.bukkit.inventory.meta.trim.TrimPattern.SPIRE;
            case "WARD" -> org.bukkit.inventory.meta.trim.TrimPattern.WARD;
            case "VEX" -> org.bukkit.inventory.meta.trim.TrimPattern.VEX;
            case "SILENCE" -> org.bukkit.inventory.meta.trim.TrimPattern.SILENCE;
            case "COAST" -> org.bukkit.inventory.meta.trim.TrimPattern.COAST;
            case "WILD" -> org.bukkit.inventory.meta.trim.TrimPattern.WILD;
            case "TIDE" -> org.bukkit.inventory.meta.trim.TrimPattern.TIDE;
            case "SNOUT" -> org.bukkit.inventory.meta.trim.TrimPattern.SNOUT;
            case "BOLT" -> org.bukkit.inventory.meta.trim.TrimPattern.BOLT;
            case "FLOW" -> org.bukkit.inventory.meta.trim.TrimPattern.FLOW;
            default -> org.bukkit.inventory.meta.trim.TrimPattern.SENTRY;
        };
    }

    private static Map<String, Item> parseList(CosmeticCategory category, List<PluginConfig.CosmeticDefinition> defs,
                                               Herald herald, ConfigIssues issues) {
        Map<String, Item> map = new LinkedHashMap<>();
        for (PluginConfig.CosmeticDefinition def : defs) {
            Material icon = Material.matchMaterial(def.icon().toUpperCase(Locale.ROOT));
            if (icon == null || !icon.isItem()) {
                issues.warn("config.yml", "cosmetics." + category.id() + "." + def.id() + ".icon",
                        "ongeldig icoon '" + def.icon() + "'; PAPER wordt gebruikt.");
                icon = Material.PAPER;
            }
            Particle particle = null;
            boolean rainbow = false;
            Color dustColor = null;
            if (category == CosmeticCategory.ARROW_TRAIL) {
                String rawParticle = def.value().trim().toUpperCase(Locale.ROOT);
                if ("RAINBOW".equals(rawParticle)) {
                    rainbow = true;
                    particle = Particle.DUST;
                } else {
                    try {
                        particle = Particle.valueOf(rawParticle);
                    } catch (IllegalArgumentException ex) {
                        issues.warn("config.yml", "cosmetics.arrow-trails." + def.id() + ".particle",
                                "onbekende particle '" + def.value() + "'; FLAME wordt gebruikt.");
                        particle = Particle.FLAME;
                    }
                }
                if (def.color() != null && !def.color().isBlank()) {
                    TextColor parsed = TextColor.fromHexString(def.color().trim());
                    if (parsed != null) {
                        dustColor = Color.fromRGB(parsed.value());
                    }
                }
            }
            Component name = herald.parse(def.name()).decoration(TextDecoration.ITALIC, false);
            map.put(def.id(), new Item(category, def.id(), name, def.value(), dustColor, particle, rainbow, icon, def.price()));
        }
        return Collections.unmodifiableMap(map);
    }

    public boolean enabled() {
        return enabled;
    }

    public List<Item> all(CosmeticCategory category) {
        Map<String, Item> map = items.get(category);
        return map == null ? List.of() : List.copyOf(map.values());
    }

    public Optional<Item> get(CosmeticCategory category, String id) {
        if (id == null || id.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Item> map = items.get(category);
        return map == null ? Optional.empty() : Optional.ofNullable(map.get(id.toLowerCase(Locale.ROOT)));
    }
}
