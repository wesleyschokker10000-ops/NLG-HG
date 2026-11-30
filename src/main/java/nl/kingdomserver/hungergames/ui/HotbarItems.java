package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Unbreakable;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Optional;

/**
 * De speciale items in de hotbar: rijkskeuze, verlaten, toeschouwerskompas en de kroon.
 */
public final class HotbarItems {

    public enum Type { KINGDOM_SELECTOR, LEAVE, SPECTATOR_COMPASS, CROWN, MAP_SELECTOR, KIT_SELECTOR, OPTION_VOTE, ABILITY, TRACKER, QUESTS, LOBBY_SHOP, ARROW_TRAILS }

    private final NamespacedKey key;
    private final Herald herald;
    private final ItemFactory factory;

    public HotbarItems(Plugin plugin, Herald herald, ItemFactory factory) {
        this.key = new NamespacedKey(plugin, "item");
        this.herald = herald;
        this.factory = factory;
    }

    public ItemStack kingdomSelector() {
        return tagged(factory.named(Material.WHITE_BANNER, herald.render("kingdom.selector-name"),
                herald.renderList("kingdom.selector-lore")), Type.KINGDOM_SELECTOR);
    }

    public ItemStack mapSelector() {
        return tagged(factory.named(Material.MAP, herald.render("vote.selector-name"),
                herald.renderList("vote.selector-lore")), Type.MAP_SELECTOR);
    }

    public ItemStack kitSelector() {
        return tagged(factory.named(Material.IRON_SWORD, herald.render("kit.selector-name"),
                herald.renderList("kit.selector-lore")), Type.KIT_SELECTOR);
    }

    public ItemStack optionVote() {
        return tagged(factory.named(Material.WRITABLE_BOOK, herald.render("options.selector-name"),
                herald.renderList("options.selector-lore")), Type.OPTION_VOTE);
    }

    public ItemStack ability(Component kitName, int uses) {
        return tagged(factory.named(Material.NETHER_STAR, herald.render("kit.ability-name", Placeholder.component("kit", kitName)),
                herald.renderList("kit.ability-lore", Placeholder.unparsed("uses", String.valueOf(uses)))), Type.ABILITY);
    }

    public ItemStack questBook() {
        return tagged(factory.named(Material.KNOWLEDGE_BOOK, herald.render("quest.item-name"),
                herald.renderList("quest.item-lore")), Type.QUESTS);
    }

    public ItemStack tracker() {
        return tagged(factory.named(Material.COMPASS, herald.render("kit.tracker-name"),
                herald.renderList("kit.tracker-lore")), Type.TRACKER);
    }

    public ItemStack leave() {
        return tagged(factory.named(Material.RED_BED, herald.render("item.leave-name"),
                herald.renderList("item.leave-lore")), Type.LEAVE);
    }

    public ItemStack spectatorCompass() {
        return tagged(factory.named(Material.COMPASS, herald.render("item.spectator-name"),
                herald.renderList("item.spectator-lore")), Type.SPECTATOR_COMPASS);
    }

    public ItemStack lobbyShop() {
        return tagged(factory.named(Material.EMERALD, herald.render("shop.item-name"),
                herald.renderList("shop.item-lore")), Type.LOBBY_SHOP);
    }

    public ItemStack arrowTrails() {
        return tagged(factory.named(Material.SPECTRAL_ARROW, herald.render("shop.trails-item-name"),
                herald.renderList("shop.trails-item-lore")), Type.ARROW_TRAILS);
    }

    public ItemStack crown(String playerName) {
        List<Component> lore = herald.renderList("crown.item-lore", Placeholder.unparsed("player", playerName));
        ItemStack crown = factory.named(Material.GOLDEN_HELMET, herald.render("crown.item-name"), lore);
        crown.setData(DataComponentTypes.UNBREAKABLE, Unbreakable.unbreakable(false));
        return tagged(crown, Type.CROWN);
    }

    private ItemStack tagged(ItemStack item, Type type) {
        item.editPersistentDataContainer(container -> container.set(key, PersistentDataType.STRING, type.name()));
        return item;
    }

    public Optional<Type> type(ItemStack item) {
        if (item == null || item.isEmpty()) {
            return Optional.empty();
        }
        String raw = item.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (raw == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(Type.valueOf(raw));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
