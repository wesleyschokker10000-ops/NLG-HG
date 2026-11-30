package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.kingdom.Kingdom;
import nl.kingdomserver.hungergames.kingdom.KingdomRegistry;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.progression.KingdomMasteryService;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Overzicht van jouw persoonlijke Kingdom Mastery over alle 14 kingdoms (/mastery).
 */
public final class KingdomMasteryMenu extends MenuHolder {

    private final KingdomMasteryService mastery;
    private final KingdomRegistry kingdoms;
    private final Herald herald;
    private final UUID viewer;

    private KingdomMasteryMenu(KingdomMasteryService mastery, KingdomRegistry kingdoms, Herald herald, UUID viewer) {
        this.mastery = mastery;
        this.kingdoms = kingdoms;
        this.herald = herald;
        this.viewer = viewer;
        int rows = Math.max(1, Math.min(6, (int) Math.ceil(kingdoms.all().size() / 9.0)));
        this.inventory = Bukkit.createInventory(this, rows * 9, herald.render("mastery.menu-title"));
    }

    public static void open(KingdomMasteryService mastery, KingdomRegistry kingdoms, Herald herald, Player player) {
        if (!mastery.enabled() || !kingdoms.enabled()) {
            herald.send(player, "mastery.disabled");
            return;
        }
        new KingdomMasteryMenu(mastery, kingdoms, herald, player.getUniqueId()).open(player);
    }

    @Override
    public void render() {
        inventory.clear();
        List<Kingdom> all = kingdoms.all();
        for (int i = 0; i < Math.min(all.size(), inventory.getSize()); i++) {
            Kingdom kingdom = all.get(i);
            KingdomMasteryService.Entry entry = mastery.masteryOf(viewer, kingdom.id());
            Optional<PluginConfig.MasteryTier> current = mastery.currentTier(entry.xp());
            Optional<PluginConfig.MasteryTier> next = mastery.nextTier(entry.xp());
            List<Component> lore = new ArrayList<>();
            lore.add(herald.render("mastery.lore-stats",
                    Placeholder.unparsed("games", String.valueOf(entry.games())),
                    Placeholder.unparsed("wins", String.valueOf(entry.wins()))));
            lore.add(herald.render("mastery.lore-xp", Placeholder.unparsed("xp", String.valueOf(entry.xp()))));
            lore.add(herald.render("mastery.lore-tier",
                    Placeholder.component("tier", current.map(t -> herald.parse(t.name())).orElseGet(() -> herald.render("shop.none")))));
            if (next.isPresent()) {
                lore.add(herald.render("mastery.lore-next",
                        Placeholder.component("next", herald.parse(next.get().name())),
                        Placeholder.unparsed("xp", String.valueOf(entry.xp())),
                        Placeholder.unparsed("need", String.valueOf(next.get().xp()))));
            } else {
                lore.add(herald.render("mastery.lore-max"));
            }
            ItemStack icon = ItemStack.of(kingdom.icon());
            icon.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(kingdom.prefix()));
            icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
            if (current.isPresent()) {
                icon.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(i, icon);
        }
    }

    @Override
    public void click(Player player, int slot) {
        // informatief menu
    }
}
