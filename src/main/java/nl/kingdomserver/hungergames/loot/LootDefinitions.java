package nl.kingdomserver.hungergames.loot;

import nl.kingdomserver.hungergames.config.ConfigIssues;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure, server-onafhankelijke weergave van loot.yml. Materialen, enchantments en effecten
 * worden pas in {@link LootService} tegen de registries van de server gevalideerd.
 */
public record LootDefinitions(Map<String, Tier> tiers) {

    private static final String FILE = "loot.yml";

    public record Tier(String name, int minRolls, int maxRolls, List<Entry> entries) {
    }

    /** Een loot-regel: een gewoon item ('material') of een speciaal item ('special'). */
    public record Entry(String id, String material, int weight, int minAmount, int maxAmount, String name,
                        List<String> lore, List<Enchant> enchantments, Potion potion, int damage, String special) {
    }

    public record Enchant(String key, int level, double chance) {
    }

    public record Potion(String color, List<Effect> effects) {
    }

    public record Effect(String type, int durationSeconds, int amplifier) {
    }

    public Set<String> tierNames() {
        return tiers.keySet();
    }

    public static LootDefinitions parse(ConfigurationSection root, ConfigIssues issues) {
        Map<String, Tier> tiers = new LinkedHashMap<>();
        ConfigurationSection tierSection = root.getConfigurationSection("tiers");
        if (tierSection == null) {
            issues.warn(FILE, "tiers", "ontbreekt; kisten blijven leeg.");
            return new LootDefinitions(Map.of());
        }
        for (String tierName : tierSection.getKeys(false)) {
            ConfigurationSection section = tierSection.getConfigurationSection(tierName);
            if (section == null) {
                issues.warn(FILE, "tiers." + tierName, "moet een sectie zijn.");
                continue;
            }
            String key = tierName.toLowerCase(Locale.ROOT);
            int minRolls = section.getInt("rolls.min", 3);
            int maxRolls = section.getInt("rolls.max", Math.max(minRolls, 5));
            if (minRolls < 0 || maxRolls < minRolls || maxRolls > 27) {
                issues.warn(FILE, "tiers." + tierName + ".rolls", "min/max moeten 0..27 zijn met min <= max. 3..5 wordt gebruikt.");
                minRolls = 3;
                maxRolls = 5;
            }
            List<Entry> entries = new ArrayList<>();
            List<Map<?, ?>> items = section.getMapList("items");
            for (int i = 0; i < items.size(); i++) {
                Entry entry = parseEntry(items.get(i), "tiers." + tierName + ".items[" + i + "]", key + "#" + i, issues);
                if (entry != null) {
                    entries.add(entry);
                }
            }
            if (entries.isEmpty()) {
                issues.warn(FILE, "tiers." + tierName, "bevat geen geldige items.");
            }
            tiers.put(key, new Tier(key, minRolls, maxRolls, List.copyOf(entries)));
        }
        return new LootDefinitions(Collections.unmodifiableMap(tiers));
    }

    private static Entry parseEntry(Map<?, ?> map, String path, String id, ConfigIssues issues) {
        Object material = map.get("material");
        Object special = map.get("special");
        if (material == null && special == null) {
            issues.warn(FILE, path, "mist 'material' of 'special'; item overgeslagen.");
            return null;
        }
        int weight = intOr(map.get("weight"), 1);
        if (weight <= 0) {
            issues.warn(FILE, path + ".weight", "moet groter dan 0 zijn; item overgeslagen.");
            return null;
        }
        int minAmount;
        int maxAmount;
        Object amount = map.get("amount");
        if (amount instanceof Map<?, ?> range) {
            minAmount = intOr(range.get("min"), 1);
            maxAmount = intOr(range.get("max"), minAmount);
        } else {
            minAmount = intOr(amount, 1);
            maxAmount = minAmount;
        }
        if (minAmount < 1 || maxAmount < minAmount || maxAmount > 64) {
            issues.warn(FILE, path + ".amount", "moet 1..64 zijn met min <= max; 1 wordt gebruikt.");
            minAmount = 1;
            maxAmount = 1;
        }

        List<String> lore = new ArrayList<>();
        if (map.get("lore") instanceof List<?> rawLore) {
            for (Object line : rawLore) {
                lore.add(String.valueOf(line));
            }
        }

        List<Enchant> enchants = new ArrayList<>();
        if (map.get("enchantments") instanceof List<?> rawEnchants) {
            for (int i = 0; i < rawEnchants.size(); i++) {
                if (!(rawEnchants.get(i) instanceof Map<?, ?> enchant) || enchant.get("type") == null) {
                    issues.warn(FILE, path + ".enchantments[" + i + "]", "heeft 'type' nodig; overgeslagen.");
                    continue;
                }
                int level = intOr(enchant.get("level"), 1);
                double chance = doubleOr(enchant.get("chance"), 1.0);
                if (level < 1 || level > 255 || chance <= 0 || chance > 1) {
                    issues.warn(FILE, path + ".enchantments[" + i + "]", "level 1..255 en chance (0..1] verwacht; overgeslagen.");
                    continue;
                }
                enchants.add(new Enchant(String.valueOf(enchant.get("type")).toLowerCase(Locale.ROOT), level, chance));
            }
        }

        Potion potion = null;
        if (map.get("potion") instanceof Map<?, ?> rawPotion) {
            List<Effect> effects = new ArrayList<>();
            if (rawPotion.get("effects") instanceof List<?> rawEffects) {
                for (int i = 0; i < rawEffects.size(); i++) {
                    if (!(rawEffects.get(i) instanceof Map<?, ?> effect) || effect.get("type") == null) {
                        issues.warn(FILE, path + ".potion.effects[" + i + "]", "heeft 'type' nodig; overgeslagen.");
                        continue;
                    }
                    int duration = intOr(effect.get("duration"), 30);
                    int amplifier = intOr(effect.get("amplifier"), 0);
                    if (duration < 1 || amplifier < 0 || amplifier > 9) {
                        issues.warn(FILE, path + ".potion.effects[" + i + "]", "duration >= 1 en amplifier 0..9 verwacht; overgeslagen.");
                        continue;
                    }
                    effects.add(new Effect(String.valueOf(effect.get("type")).toLowerCase(Locale.ROOT), duration, amplifier));
                }
            }
            Object color = rawPotion.get("color");
            potion = new Potion(color == null ? null : String.valueOf(color), List.copyOf(effects));
        }

        int damage = intOr(map.get("damage"), 0);
        if (damage < 0) {
            issues.warn(FILE, path + ".damage", "mag niet negatief zijn; 0 wordt gebruikt.");
            damage = 0;
        }

        Object name = map.get("name");
        return new Entry(id, material == null ? null : String.valueOf(material), weight, minAmount, maxAmount,
                name == null ? null : String.valueOf(name), List.copyOf(lore), List.copyOf(enchants), potion, damage,
                special == null ? null : String.valueOf(special).toLowerCase(Locale.ROOT));
    }

    private static int intOr(Object value, int def) {
        return value instanceof Number number ? number.intValue() : def;
    }

    private static double doubleOr(Object value, double def) {
        return value instanceof Number number ? number.doubleValue() : def;
    }
}
