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

import java.util.List;
import java.util.UUID;

/**
 * De hoofd-GUI van de Lobby Winkel: Chatkleuren, Optionele Prefixen, Arrow Trails, Kill Effecten en Overwinningseffecten.
 */
public final class LobbyShopMenu extends MenuHolder {

    private final CosmeticService cosmetics;
    private final CoinService coins;
    private final Herald herald;
    private final SoundPalette sounds;
    private final UUID viewer;

    private LobbyShopMenu(CosmeticService cosmetics, CoinService coins, Herald herald, SoundPalette sounds, UUID viewer) {
        this.cosmetics = cosmetics;
        this.coins = coins;
        this.herald = herald;
        this.sounds = sounds;
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, 36, herald.render("shop.menu-title"));
    }

    public static void open(CosmeticService cosmetics, CoinService coins, Herald herald, SoundPalette sounds, Player player) {
        if (!cosmetics.registry().enabled()) {
            herald.send(player, "shop.disabled");
            return;
        }
        new LobbyShopMenu(cosmetics, coins, herald, sounds, player.getUniqueId()).open(player);
    }

    @Override
    public void render() {
        inventory.clear();
        setCategory(10, Material.PAINTING, CosmeticCategory.CHAT_COLOR, "chat-colors");
        setCategory(11, Material.NAME_TAG, CosmeticCategory.PREFIX, "prefixes");
        setCategory(13, Material.SPECTRAL_ARROW, CosmeticCategory.ARROW_TRAIL, "arrow-trails");
        setCategory(15, Material.DIAMOND_SWORD, CosmeticCategory.KILL_EFFECT, "kill-effects");
        setCategory(16, Material.FIREWORK_ROCKET, CosmeticCategory.WIN_EFFECT, "win-effects");

        setCategory(20, Material.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE, CosmeticCategory.TRIM_PATTERN, "trim-patterns");
        setCategory(22, Material.BELL, CosmeticCategory.KILL_SOUND, "kill-sounds");
        setCategory(24, Material.WRITABLE_BOOK, CosmeticCategory.KILL_MESSAGE, "kill-messages");

        ItemStack wallet = ItemStack.of(Material.SUNFLOWER);
        wallet.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("shop.wallet",
                Placeholder.unparsed("total", String.valueOf(coins.balance(viewer))))));
        inventory.setItem(31, wallet);
    }

    private void setCategory(int slot, Material material, CosmeticCategory category, String key) {
        Component active = cosmetics.equipped(viewer, category)
                .map(CosmeticRegistry.Item::name)
                .orElseGet(() -> herald.render("shop.none"));
        ItemStack icon = ItemStack.of(material);
        icon.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("shop.category." + key + "-name")));
        List<Component> lore = herald.renderList("shop.category." + key + "-lore", Placeholder.component("active", active));
        icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
        inventory.setItem(slot, icon);
    }

    @Override
    public void click(Player player, int slot) {
        CosmeticCategory target = switch (slot) {
            case 10 -> CosmeticCategory.CHAT_COLOR;
            case 11 -> CosmeticCategory.PREFIX;
            case 13 -> CosmeticCategory.ARROW_TRAIL;
            case 15 -> CosmeticCategory.KILL_EFFECT;
            case 16 -> CosmeticCategory.WIN_EFFECT;
            case 20 -> CosmeticCategory.TRIM_PATTERN;
            case 22 -> CosmeticCategory.KILL_SOUND;
            case 24 -> CosmeticCategory.KILL_MESSAGE;
            default -> null;
        };
        if (target != null) {
            CosmeticCategoryMenu.open(target, cosmetics, coins, herald, sounds, player);
        }
    }
}
