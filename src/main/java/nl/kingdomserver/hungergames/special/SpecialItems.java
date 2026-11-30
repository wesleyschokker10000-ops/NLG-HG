package nl.kingdomserver.hungergames.special;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Maakt en herkent de speciale items. Elk item draagt zijn soort (en eventueel het aantal ladingen)
 * in de persistent data container.
 */
public final class SpecialItems {

    public enum Type {
        KONINGSKANON(Material.FIRE_CHARGE, false),
        SPRINGLAARZEN(Material.CHAINMAIL_BOOTS, true),
        GELUKSBLOK(Material.SPONGE, false),
        ROOKBOM(Material.SNOWBALL, false),
        ENTERHAAK(Material.FISHING_ROD, true),
        HOORN(Material.GOAT_HORN, false);

        private final Material material;
        private final boolean charged;

        Type(Material material, boolean charged) {
            this.material = material;
            this.charged = charged;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Optional<Type> byId(String id) {
            for (Type type : values()) {
                if (type.id().equalsIgnoreCase(id)) {
                    return Optional.of(type);
                }
            }
            return Optional.empty();
        }
    }

    private final NamespacedKey typeKey;
    private final NamespacedKey chargesKey;
    private final Herald herald;
    private final ItemFactory factory;
    private final Supplier<PluginConfig.Specials> settings;

    public SpecialItems(Plugin plugin, Herald herald, ItemFactory factory, Supplier<PluginConfig.Specials> settings) {
        this.typeKey = new NamespacedKey(plugin, "special");
        this.chargesKey = new NamespacedKey(plugin, "charges");
        this.herald = herald;
        this.factory = factory;
        this.settings = settings;
    }

    public ItemStack create(Type type) {
        int charges = switch (type) {
            case SPRINGLAARZEN -> settings.get().bootCharges();
            case ENTERHAAK -> settings.get().hookUses();
            default -> 0;
        };
        ItemStack item = factory.named(type.material, herald.render("special." + type.id() + ".name"), List.of());
        item.editPersistentDataContainer(container -> {
            container.set(typeKey, PersistentDataType.STRING, type.name());
            if (type.charged) {
                container.set(chargesKey, PersistentDataType.INTEGER, charges);
            }
        });
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        updateLore(item, type, charges);
        return item;
    }

    public Optional<Type> type(ItemStack item) {
        if (item == null || item.isEmpty()) {
            return Optional.empty();
        }
        String raw = item.getPersistentDataContainer().get(typeKey, PersistentDataType.STRING);
        if (raw == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(Type.valueOf(raw));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    public boolean is(ItemStack item, Type type) {
        return type(item).filter(found -> found == type).isPresent();
    }

    public int charges(ItemStack item) {
        Integer value = item.getPersistentDataContainer().get(chargesKey, PersistentDataType.INTEGER);
        return value == null ? 0 : value;
    }

    /** Verbruikt een lading en werkt de lore bij. @return resterende ladingen */
    public int useCharge(ItemStack item) {
        int left = Math.max(0, charges(item) - 1);
        item.editPersistentDataContainer(container -> container.set(chargesKey, PersistentDataType.INTEGER, left));
        type(item).ifPresent(type -> updateLore(item, type, left));
        return left;
    }

    private void updateLore(ItemStack item, Type type, int charges) {
        List<Component> lore = new ArrayList<>(herald.renderList("special." + type.id() + ".lore"));
        if (type.charged) {
            lore.add(herald.render("special.charges", Placeholder.unparsed("charges", String.valueOf(charges))));
        }
        item.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
    }
}
