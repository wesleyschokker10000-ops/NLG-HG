package nl.kingdomserver.hungergames.loot;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.PotionContents;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import nl.kingdomserver.hungergames.config.ConfigIssues;
import nl.kingdomserver.hungergames.theme.EffectPalette;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/**
 * Bouwt items met de data component-API van Paper 1.21.4 (naam, lore, drankeffecten, slijtage).
 */
public final class ItemFactory {

    private final Herald herald;
    private Function<String, Optional<ItemStack>> specials = id -> Optional.empty();

    public ItemFactory(Herald herald) {
        this.herald = herald;
    }

    /** Hoe 'special: <id>' in loot.yml wordt omgezet in een item. */
    public void specials(Function<String, Optional<ItemStack>> resolver) {
        this.specials = resolver;
    }

    /** Een item met nette naam en lore (niet cursief, zoals de huisstijl voorschrijft). */
    public ItemStack named(Material material, Component name, List<Component> lore) {
        ItemStack item = ItemStack.of(material);
        item.setData(DataComponentTypes.ITEM_NAME, name);
        if (!lore.isEmpty()) {
            item.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
        }
        return item;
    }

    public static Component plain(Component component) {
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** Maakt het sjabloon voor een loot-item; null als het item ongeldig is. */
    public LootTables.CompiledEntry compile(LootDefinitions.Entry entry, ConfigIssues issues) {
        String path = "items " + entry.id();
        if (entry.special() != null) {
            Optional<ItemStack> special = specials.apply(entry.special());
            if (special.isEmpty()) {
                issues.warn("loot.yml", path, "onbekend of niet toegestaan speciaal item '" + entry.special() + "'; item overgeslagen.");
                return null;
            }
            return new LootTables.CompiledEntry(special.get(), entry.minAmount(), entry.maxAmount(), List.of());
        }
        Material material = Material.matchMaterial(entry.material().toUpperCase(Locale.ROOT));
        if (material == null || !material.isItem() || material.isAir()) {
            issues.warn("loot.yml", path, "onbekend materiaal '" + entry.material() + "'; item overgeslagen.");
            return null;
        }
        ItemStack item = ItemStack.of(material);
        if (entry.name() != null) {
            item.setData(DataComponentTypes.ITEM_NAME, herald.parse(entry.name()));
        }
        if (!entry.lore().isEmpty()) {
            List<Component> lore = new ArrayList<>();
            for (String line : entry.lore()) {
                lore.add(plain(herald.parse(line)));
            }
            item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        }
        if (entry.potion() != null) {
            if (!(material == Material.POTION || material == Material.SPLASH_POTION || material == Material.LINGERING_POTION
                    || material == Material.TIPPED_ARROW)) {
                issues.warn("loot.yml", path + ".potion", "werkt alleen op dranken en pijlen; genegeerd.");
            } else {
                PotionContents.Builder builder = PotionContents.potionContents();
                Color color = EffectPalette.parseColor(entry.potion().color());
                if (color != null) {
                    builder.customColor(color);
                }
                for (LootDefinitions.Effect effect : entry.potion().effects()) {
                    PotionEffectType type = lookup(RegistryKey.MOB_EFFECT, effect.type());
                    if (type == null) {
                        issues.warn("loot.yml", path + ".potion", "onbekend effect '" + effect.type() + "' overgeslagen.");
                        continue;
                    }
                    int ticks = type.isInstant() ? 1 : effect.durationSeconds() * 20;
                    builder.addCustomEffect(new PotionEffect(type, ticks, effect.amplifier()));
                }
                item.setData(DataComponentTypes.POTION_CONTENTS, builder.build());
            }
        }
        if (entry.damage() > 0) {
            int max = material.getMaxDurability();
            if (max <= 0) {
                issues.warn("loot.yml", path + ".damage", "dit item heeft geen duurzaamheid; genegeerd.");
            } else {
                item.setData(DataComponentTypes.DAMAGE, Math.min(entry.damage(), max - 1));
            }
        }
        List<LootTables.CompiledEnchant> enchants = new ArrayList<>();
        for (LootDefinitions.Enchant enchant : entry.enchantments()) {
            Enchantment type = lookup(RegistryKey.ENCHANTMENT, enchant.key());
            if (type == null) {
                issues.warn("loot.yml", path + ".enchantments", "onbekende enchantment '" + enchant.key() + "' overgeslagen.");
                continue;
            }
            enchants.add(new LootTables.CompiledEnchant(type, enchant.level(), enchant.chance()));
        }
        int maxStack = item.getMaxStackSize();
        int min = Math.min(entry.minAmount(), maxStack);
        int max = Math.min(entry.maxAmount(), maxStack);
        return new LootTables.CompiledEntry(item, min, max, List.copyOf(enchants));
    }

    private static <T extends org.bukkit.Keyed> T lookup(RegistryKey<T> registry, String raw) {
        try {
            return RegistryAccess.registryAccess().getRegistry(registry).get(Key.key(raw.contains(":") ? raw : "minecraft:" + raw));
        } catch (InvalidKeyException ex) {
            return null;
        }
    }
}
