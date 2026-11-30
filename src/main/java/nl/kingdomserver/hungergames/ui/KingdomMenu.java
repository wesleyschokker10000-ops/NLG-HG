package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.game.Tribute;
import nl.kingdomserver.hungergames.kingdom.Kingdom;
import nl.kingdomserver.hungergames.kingdom.KingdomSelection;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.stats.KingdomStatsService;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * "Kies uw Kingdom": een banier per kingdom met het aantal strijders en wie er al bij zit.
 */
public final class KingdomMenu extends MenuHolder {

    private static final int SHOWN_MEMBERS = 5;

    private final Game game;
    private final UUID viewer;
    private final List<Kingdom> kingdoms;

    public KingdomMenu(Game game, UUID viewer) {
        this.game = game;
        this.viewer = viewer;
        List<Kingdom> all = game.kingdoms().all();
        this.kingdoms = all.subList(0, Math.min(all.size(), 54));
        int rows = Math.max(1, Math.min(6, (int) Math.ceil(kingdoms.size() / 9.0)));
        this.inventory = Bukkit.createInventory(this, rows * 9, game.services().herald().render("kingdom.menu-title"));
    }

    public Game game() {
        return game;
    }

    @Override
    public void render() {
        Herald herald = game.services().herald();
        KingdomSelection selection = game.selection();
        String mine = selection.kingdomOf(viewer).orElse(null);
        inventory.clear();
        for (int i = 0; i < kingdoms.size(); i++) {
            Kingdom kingdom = kingdoms.get(i);
            List<UUID> members = selection.members(kingdom.id());
            List<Component> lore = new ArrayList<>(kingdom.lore());
            KingdomStatsService.KingdomStats totals = game.services().kingdomStats().get(kingdom.id());
            lore.add(herald.render("kingdom.menu-stats", Placeholder.unparsed("wins", String.valueOf(totals.wins())),
                    Placeholder.unparsed("kills", String.valueOf(totals.kills()))));
            lore.add(Component.empty());
            lore.add(herald.render("kingdom.menu-members", Placeholder.unparsed("count", String.valueOf(members.size()))));
            for (int m = 0; m < Math.min(SHOWN_MEMBERS, members.size()); m++) {
                String name = game.tribute(members.get(m)).map(Tribute::name).orElse("?");
                lore.add(herald.render("kingdom.menu-member-line", Placeholder.unparsed("player", name)));
            }
            if (members.size() > SHOWN_MEMBERS) {
                lore.add(herald.render("kingdom.menu-more", Placeholder.unparsed("count", String.valueOf(members.size() - SHOWN_MEMBERS))));
            }
            lore.add(Component.empty());
            String statusKey = kingdom.id().equals(mine) ? "kingdom.menu-selected"
                    : selection.canJoin(viewer, kingdom.id()) ? "kingdom.menu-click" : "kingdom.menu-full";
            lore.add(herald.render(statusKey));
            ItemStack icon = ItemStack.of(kingdom.icon());
            icon.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(kingdom.prefix()));
            icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
            if (kingdom.id().equals(mine)) {
                icon.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(i, icon);
        }
    }

    @Override
    public void click(Player player, int slot) {
        if (slot < 0 || slot >= kingdoms.size()) {
            return;
        }
        game.chooseKingdom(player, kingdoms.get(slot).id());
    }
}
