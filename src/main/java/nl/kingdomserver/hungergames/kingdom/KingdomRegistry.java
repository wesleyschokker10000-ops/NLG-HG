package nl.kingdomserver.hungergames.kingdom;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Material;
import org.bukkit.inventory.meta.trim.TrimMaterial;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * De kingdoms uit config.yml, met hun namen, prefixen en armor trims al omgezet. Onveranderlijk;
 * bij herladen wordt een nieuw register gemaakt.
 */
public final class KingdomRegistry {

    private final boolean enabled;
    private final PluginConfig.KingdomMode mode;
    private final boolean fairBalance;
    private final int maxDifference;
    private final Map<String, Kingdom> kingdoms;

    private KingdomRegistry(boolean enabled, PluginConfig.KingdomMode mode, boolean fairBalance, int maxDifference,
                            Map<String, Kingdom> kingdoms) {
        this.enabled = enabled;
        this.mode = mode;
        this.fairBalance = fairBalance;
        this.maxDifference = maxDifference;
        this.kingdoms = Collections.unmodifiableMap(kingdoms);
    }

    public static KingdomRegistry build(PluginConfig.Kingdoms config, Herald herald, Logger logger) {
        Map<String, Kingdom> kingdoms = new LinkedHashMap<>();
        for (PluginConfig.KingdomDefinition definition : config.list()) {
            TextColor color = parseColor(definition.color());
            if (color == null) {
                logger.warning("Kingdom '" + definition.id() + "' heeft een ongeldige kleur '" + definition.color() + "'; wit wordt gebruikt.");
                color = NamedTextColor.WHITE;
            }
            Material icon = Material.matchMaterial(definition.icon().toUpperCase(Locale.ROOT));
            if (icon == null || !icon.isItem()) {
                logger.warning("Kingdom '" + definition.id() + "' heeft een ongeldig icoon '" + definition.icon() + "'; WHITE_BANNER wordt gebruikt.");
                icon = Material.WHITE_BANNER;
            }
            TrimMaterial trim = parseTrim(definition.trim());
            if (definition.trim() != null && !definition.trim().isBlank() && trim == null) {
                logger.warning("Kingdom '" + definition.id() + "' heeft een onbekende armor trim '" + definition.trim() + "'; geen trim wordt gebruikt.");
            }
            List<Component> lore = new ArrayList<>();
            for (String line : definition.lore()) {
                lore.add(herald.parse(line).decoration(TextDecoration.ITALIC, false));
            }
            Component name = herald.parse(definition.name());
            Component prefix = definition.prefix() != null && !definition.prefix().isBlank()
                    ? herald.parse(definition.prefix())
                    : herald.parse("<gray>[<name><gray>]", Placeholder.component("name", name));
            kingdoms.put(definition.id(), new Kingdom(definition.id(), name, prefix, color, icon, trim, List.copyOf(lore)));
        }
        return new KingdomRegistry(config.enabled() && !kingdoms.isEmpty(), config.mode(), config.fairBalance(),
                config.maxDifference(), kingdoms);
    }

    /** Ondersteunt zowel hex-kleuren (#55FFFF) als Minecraft-kleurnamen (red, dark_aqua, gold, enz.). */
    public static TextColor parseColor(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("#")) {
            return TextColor.fromHexString(trimmed);
        }
        return NamedTextColor.NAMES.value(trimmed.toLowerCase(Locale.ROOT));
    }

    /** Zet een trim-naam uit config.yml (zoals REDSTONE, EMERALD, GOLD) om naar een TrimMaterial. */
    public static TrimMaterial parseTrim(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "QUARTZ" -> TrimMaterial.QUARTZ;
            case "IRON" -> TrimMaterial.IRON;
            case "NETHERITE" -> TrimMaterial.NETHERITE;
            case "REDSTONE" -> TrimMaterial.REDSTONE;
            case "COPPER" -> TrimMaterial.COPPER;
            case "GOLD" -> TrimMaterial.GOLD;
            case "EMERALD" -> TrimMaterial.EMERALD;
            case "DIAMOND" -> TrimMaterial.DIAMOND;
            case "LAPIS" -> TrimMaterial.LAPIS;
            case "AMETHYST" -> TrimMaterial.AMETHYST;
            case "RESIN" -> TrimMaterial.RESIN;
            default -> null;
        };
    }

    public boolean enabled() {
        return enabled;
    }

    public boolean rijkenstrijd() {
        return enabled && mode == PluginConfig.KingdomMode.RIJKENSTRIJD && kingdoms.size() >= 2;
    }

    public boolean fairBalance() {
        return enabled && fairBalance && kingdoms.size() >= 2;
    }

    public int maxDifference() {
        return maxDifference;
    }

    public List<Kingdom> all() {
        return List.copyOf(kingdoms.values());
    }

    public List<String> ids() {
        return List.copyOf(kingdoms.keySet());
    }

    public Optional<Kingdom> get(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(kingdoms.get(id.toLowerCase(Locale.ROOT)));
    }

    public KingdomSelection newSelection(int capacity) {
        return new KingdomSelection(enabled ? ids() : List.of(), rijkenstrijd() || fairBalance(), maxDifference, capacity);
    }
}
