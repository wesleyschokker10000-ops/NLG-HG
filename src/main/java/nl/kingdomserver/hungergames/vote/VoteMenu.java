package nl.kingdomserver.hungergames.vote;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.arena.Arena;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.ui.MenuHolder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Het stemmenu: een kaart per vrij toernooiveld met het aantal stemmen.
 */
final class VoteMenu extends MenuHolder {

    private final MapVoteService votes;
    private final Herald herald;
    private final UUID viewer;
    private final List<Arena> shown = new ArrayList<>();

    VoteMenu(MapVoteService votes, Herald herald, UUID viewer) {
        this.votes = votes;
        this.herald = herald;
        this.viewer = viewer;
        int count = Math.max(1, Math.min(54, votes.standings().size()));
        this.inventory = Bukkit.createInventory(this, Math.min(6, (int) Math.ceil(count / 9.0)) * 9, herald.render("vote.menu-title"));
    }

    @Override
    public void render() {
        inventory.clear();
        shown.clear();
        String mine = votes.voteOf(viewer).orElse(null);
        for (Map.Entry<Arena, Integer> entry : votes.standings().entrySet()) {
            if (shown.size() >= inventory.getSize()) {
                break;
            }
            Arena arena = entry.getKey();
            boolean chosen = arena.name().equals(mine);
            List<Component> lore = new ArrayList<>();
            lore.add(herald.render("vote.menu-votes", Placeholder.unparsed("votes", String.valueOf(entry.getValue()))));
            lore.add(herald.render("vote.menu-players",
                    Placeholder.unparsed("min", String.valueOf(arena.minPlayers())),
                    Placeholder.unparsed("max", String.valueOf(arena.maxPlayers()))));
            lore.add(Component.empty());
            lore.add(herald.render(chosen ? "vote.menu-yours" : "vote.menu-click"));
            ItemStack icon = ItemStack.of(chosen ? Material.FILLED_MAP : Material.MAP, Math.max(1, Math.min(64, entry.getValue())));
            icon.setData(DataComponentTypes.ITEM_NAME, herald.parse("<primary>" + MapVoteService.displayName(arena)));
            icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
            if (chosen) {
                icon.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(shown.size(), icon);
            shown.add(arena);
        }
    }

    @Override
    public void click(Player player, int slot) {
        if (slot >= 0 && slot < shown.size()) {
            votes.vote(player, shown.get(slot).name());
        }
    }
}
