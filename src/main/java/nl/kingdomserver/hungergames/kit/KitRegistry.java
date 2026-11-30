package nl.kingdomserver.hungergames.kit;

import net.kyori.adventure.text.Component;
import nl.kingdomserver.hungergames.config.ConfigIssues;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * De klassen uit config.yml, gecontroleerd tegen de registries van de server.
 */
public final class KitRegistry {

    /** Een speelklare klasse. */
    public record Kit(String id, Component name, Material icon, int price, List<Component> lore, List<ItemStack> items,
                      List<PotionEffect> startEffects, List<PotionEffect> killEffects, PotionEffect ability,
                      int abilityUses, boolean tracker, boolean randomPotion, List<Upgrade> upgrades) {

        public boolean free() {
            return price <= 0;
        }

        public int maxLevel() {
            return upgrades.size();
        }

        /** Alle bonussen tot en met dit niveau bij elkaar. */
        public Upgrade bonus(int level) {
            int seconds = 0;
            int uses = 0;
            List<ItemStack> extra = new ArrayList<>();
            for (int i = 0; i < Math.min(level, upgrades.size()); i++) {
                Upgrade upgrade = upgrades.get(i);
                seconds += upgrade.effectSeconds();
                uses += upgrade.abilityUses();
                extra.addAll(upgrade.items());
            }
            return new Upgrade(0, List.of(), List.copyOf(extra), seconds, uses);
        }
    }

    /** Een upgrade-niveau van een klasse. */
    public record Upgrade(int price, List<Component> lore, List<ItemStack> items, int effectSeconds, int abilityUses) {
    }

    public static final KitRegistry EMPTY = new KitRegistry(false, Map.of());

    private final boolean enabled;
    private final Map<String, Kit> kits;

    private KitRegistry(boolean enabled, Map<String, Kit> kits) {
        this.enabled = enabled;
        this.kits = kits;
    }

    /** Main thread: materialen en effecten worden in de registries opgezocht. */
    public static KitRegistry build(PluginConfig.Kits config, Herald herald, ConfigIssues issues) {
        Map<String, Kit> kits = new LinkedHashMap<>();
        for (PluginConfig.KitDefinition definition : config.list()) {
            String path = "kits.list." + definition.id();
            Material icon = Material.matchMaterial(definition.icon().toUpperCase(Locale.ROOT));
            if (icon == null || !icon.isItem()) {
                issues.warn("config.yml", path + ".icon", "onbekend materiaal '" + definition.icon() + "'; IRON_SWORD wordt gebruikt.");
                icon = Material.IRON_SWORD;
            }
            List<ItemStack> items = items(definition.items(), path + ".items", issues);
            List<Upgrade> upgrades = new ArrayList<>();
            for (int i = 0; i < definition.upgrades().size(); i++) {
                PluginConfig.KitUpgrade upgrade = definition.upgrades().get(i);
                upgrades.add(new Upgrade(upgrade.price(), upgrade.lore().stream().map(herald::parse).toList(),
                        items(upgrade.items(), path + ".upgrades[" + i + "].items", issues),
                        upgrade.effectSeconds(), upgrade.abilityUses()));
            }
            PotionEffect ability = definition.ability() == null ? null : effect(definition.ability(), path + ".ability", issues);
            kits.put(definition.id(), new Kit(
                    definition.id(),
                    herald.parse(definition.name()),
                    icon,
                    definition.price(),
                    definition.lore().stream().map(herald::parse).toList(),
                    List.copyOf(items),
                    effects(definition.startEffects(), path + ".start-effects", issues),
                    effects(definition.killEffects(), path + ".kill-effects", issues),
                    ability,
                    definition.abilityUses(),
                    definition.tracker(),
                    definition.randomPotion(),
                    List.copyOf(upgrades)));
        }
        return new KitRegistry(config.enabled() && !kits.isEmpty(), Map.copyOf(kits));
    }

    /** Leest "MATERIAAL" of "MATERIAAL:aantal". */
    private static List<ItemStack> items(List<String> raws, String path, ConfigIssues issues) {
        List<ItemStack> items = new ArrayList<>();
        for (String raw : raws) {
            String[] parts = raw.split(":");
            Material material = Material.matchMaterial(parts[0].trim().toUpperCase(Locale.ROOT));
            int amount = 1;
            if (parts.length > 1) {
                try {
                    amount = Math.max(1, Math.min(64, Integer.parseInt(parts[1].trim())));
                } catch (NumberFormatException ex) {
                    amount = 1;
                }
            }
            if (material == null || !material.isItem() || material.isAir()) {
                issues.warn("config.yml", path, "onbekend materiaal '" + raw + "'; overgeslagen.");
                continue;
            }
            items.add(ItemStack.of(material, amount));
        }
        return List.copyOf(items);
    }

    private static List<PotionEffect> effects(List<PluginConfig.EffectSpec> specs, String path, ConfigIssues issues) {
        List<PotionEffect> list = new ArrayList<>();
        for (PluginConfig.EffectSpec spec : specs) {
            PotionEffect effect = effect(spec, path, issues);
            if (effect != null) {
                list.add(effect);
            }
        }
        return List.copyOf(list);
    }

    private static PotionEffect effect(PluginConfig.EffectSpec spec, String path, ConfigIssues issues) {
        NamespacedKey key = NamespacedKey.fromString(spec.type());
        PotionEffectType type = key == null ? null : Registry.EFFECT.get(key);
        if (type == null) {
            issues.warn("config.yml", path, "onbekend effect '" + spec.type() + "'; overgeslagen.");
            return null;
        }
        return new PotionEffect(type, spec.seconds() * 20, spec.amplifier());
    }

    public boolean enabled() {
        return enabled;
    }

    public List<Kit> all() {
        return kits.values().stream().sorted(Comparator.comparingInt(Kit::price).thenComparing(Kit::id)).toList();
    }

    public Optional<Kit> get(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(kits.get(id));
    }
}
