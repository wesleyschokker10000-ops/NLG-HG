package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.cosmetic.CosmeticCategory;
import nl.kingdomserver.hungergames.cosmetic.CosmeticRegistry;
import nl.kingdomserver.hungergames.cosmetic.CosmeticService;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Categorie-menu in de Lobby Winkel: kopen met Coins, aanzetten of uitzetten (optioneel).
 */
public final class CosmeticCategoryMenu extends MenuHolder {

    private final CosmeticCategory category;
    private final CosmeticService cosmetics;
    private final CoinService coins;
    private final Herald herald;
    private final SoundPalette sounds;
    private final UUID viewer;
    private final List<CosmeticRegistry.Item> items;

    private CosmeticCategoryMenu(CosmeticCategory category, CosmeticService cosmetics, CoinService coins,
                                 Herald herald, SoundPalette sounds, UUID viewer) {
        this.category = category;
        this.cosmetics = cosmetics;
        this.coins = coins;
        this.herald = herald;
        this.sounds = sounds;
        this.viewer = viewer;
        List<CosmeticRegistry.Item> all = cosmetics.registry().all(category);
        this.items = all.subList(0, Math.min(all.size(), 45));
        int rows = Math.max(1, Math.min(5, (int) Math.ceil(Math.max(1, items.size()) / 9.0))) + 1;
        this.inventory = Bukkit.createInventory(this, rows * 9, herald.render(titleKey(category)));
    }

    public static void open(CosmeticCategory category, CosmeticService cosmetics, CoinService coins,
                            Herald herald, SoundPalette sounds, Player player) {
        if (!cosmetics.registry().enabled()) {
            herald.send(player, "shop.disabled");
            return;
        }
        new CosmeticCategoryMenu(category, cosmetics, coins, herald, sounds, player.getUniqueId()).open(player);
    }

    private static String titleKey(CosmeticCategory category) {
        return switch (category) {
            case CHAT_COLOR -> "shop.menu-chat-colors";
            case PREFIX -> "shop.menu-prefixes";
            case ARROW_TRAIL -> "shop.menu-arrow-trails";
            case KILL_EFFECT -> "shop.menu-kill-effects";
            case WIN_EFFECT -> "shop.menu-win-effects";
            case TRIM_PATTERN -> "shop.menu-trim-patterns";
            case KILL_SOUND -> "shop.menu-kill-sounds";
            case KILL_MESSAGE -> "shop.menu-kill-messages";
        };
    }

    @Override
    public void render() {
        inventory.clear();
        String activeId = cosmetics.equippedId(viewer, category).orElse(null);
        int balance = coins.balance(viewer);
        for (int i = 0; i < items.size(); i++) {
            CosmeticRegistry.Item item = items.get(i);
            boolean owned = cosmetics.owns(viewer, item);
            boolean equipped = item.id().equals(activeId);
            String statusKey;
            if (equipped) {
                statusKey = "shop.status-equipped";
            } else if (owned) {
                statusKey = item.free() ? "shop.status-free" : "shop.status-owned";
            } else {
                statusKey = balance >= item.price() ? "shop.status-buy" : "shop.status-too-expensive";
            }
            List<Component> lore = new ArrayList<>();
            lore.add(herald.render(statusKey,
                    Placeholder.unparsed("price", String.valueOf(item.price())),
                    Placeholder.unparsed("total", String.valueOf(balance))));
            ItemStack icon = ItemStack.of(item.icon());
            icon.setData(DataComponentTypes.ITEM_NAME, item.name());
            icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
            if (equipped) {
                icon.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(i, icon);
        }

        int bottomStart = inventory.getSize() - 9;
        ItemStack back = ItemStack.of(Material.ARROW);
        back.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("shop.back")));
        inventory.setItem(bottomStart, back);

        ItemStack wallet = ItemStack.of(Material.SUNFLOWER);
        wallet.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("shop.wallet",
                Placeholder.unparsed("total", String.valueOf(balance)))));
        inventory.setItem(bottomStart + 4, wallet);

        ItemStack clear = ItemStack.of(Material.BARRIER);
        clear.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("shop.clear-name")));
        clear.setData(DataComponentTypes.LORE, ItemLore.lore(herald.renderList("shop.clear-lore").stream().map(ItemFactory::plain).toList()));
        inventory.setItem(bottomStart + 8, clear);
    }

    @Override
    public void click(Player player, int slot) {
        int bottomStart = inventory.getSize() - 9;
        if (slot == bottomStart) {
            LobbyShopMenu.open(cosmetics, coins, herald, sounds, player);
            return;
        }
        if (slot == bottomStart + 8) {
            cosmetics.unequip(player, category);
            herald.send(player, "shop.cleared",
                    Placeholder.component("category", herald.render("shop.category-name-" + category.id())));
            sounds.play(player, SoundPalette.Cue.KINGDOM_SELECT);
            render();
            return;
        }
        if (slot < 0 || slot >= items.size()) {
            return;
        }
        CosmeticRegistry.Item item = items.get(slot);
        if (cosmetics.owns(player.getUniqueId(), item)) {
            cosmetics.equip(player, item);
            herald.send(player, "shop.equipped", Placeholder.component("item", item.name()));
            sounds.play(player, SoundPalette.Cue.KINGDOM_SELECT);
            render();
            return;
        }
        cosmetics.purchase(player, item).thenAccept(result -> {
            if (!player.isOnline()) {
                return;
            }
            switch (result) {
                case BOUGHT -> {
                    cosmetics.equip(player, item);
                    herald.send(player, "shop.bought",
                            Placeholder.component("item", item.name()),
                            Placeholder.unparsed("price", String.valueOf(item.price())),
                            Placeholder.unparsed("total", String.valueOf(coins.balance(player.getUniqueId()))));
                    sounds.play(player, SoundPalette.Cue.CROWN);
                }
                case ALREADY_OWNED -> {
                    cosmetics.equip(player, item);
                    herald.send(player, "shop.equipped", Placeholder.component("item", item.name()));
                    sounds.play(player, SoundPalette.Cue.KINGDOM_SELECT);
                }
                case TOO_FEW_COINS -> {
                    herald.send(player, "shop.too-few-coins",
                            Placeholder.unparsed("price", String.valueOf(item.price())),
                            Placeholder.unparsed("total", String.valueOf(coins.balance(player.getUniqueId()))));
                    sounds.play(player, SoundPalette.Cue.DENIED);
                }
                case FAILED -> herald.send(player, "general.internal-error");
            }
            if (player.getOpenInventory().getTopInventory().getHolder(false) == this) {
                render();
            }
        });
    }
}
