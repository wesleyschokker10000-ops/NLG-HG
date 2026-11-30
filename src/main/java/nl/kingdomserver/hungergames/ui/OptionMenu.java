package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.game.OptionCategory;
import nl.kingdomserver.hungergames.game.RoundExtras;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Stemmen op de opties van de ronde (Gamestyle, Solo/Duo, Tijd, Weer, Specials, Levens, Tempo).
 * Als er meer dan 6 categorieën zijn, worden twee 2-keuze-categorieën netjes naast elkaar op dezelfde rij gezet.
 */
public final class OptionMenu extends MenuHolder {

    private record Choice(OptionCategory category, String choice) {
    }

    private final RoundExtras extras;
    private final Herald herald;
    private final UUID viewer;
    private final List<OptionCategory> categories;
    private final Map<Integer, Choice> slots = new HashMap<>();

    public OptionMenu(RoundExtras extras, Herald herald, UUID viewer) {
        this.extras = extras;
        this.herald = herald;
        this.viewer = viewer;
        this.categories = extras.categories();
        int rows = Math.max(1, Math.min(6, categories.size()));
        this.inventory = Bukkit.createInventory(this, rows * 9, herald.render("options.menu-title"));
    }

    public RoundExtras extras() {
        return extras;
    }

    @Override
    public void render() {
        inventory.clear();
        slots.clear();
        if (categories.size() <= 6) {
            for (int row = 0; row < categories.size(); row++) {
                placeCategory(categories.get(row), row * 9, row * 9 + 2);
            }
            return;
        }
        // Meer dan 6 categorieën (bijv. 7 met Solo/Duo): zet de eerste 5 op eigen rij en pak de laatste 2 op rij 5 naast elkaar
        for (int row = 0; row < 5; row++) {
            placeCategory(categories.get(row), row * 9, row * 9 + 2);
        }
        placeCategory(categories.get(5), 45, 46);
        placeCategory(categories.get(6), 50, 51);
    }

    private void placeCategory(OptionCategory category, int labelSlot, int firstChoiceSlot) {
        String mine = extras.voteOf(viewer, category).orElse(null);
        ItemStack label = ItemStack.of(Material.PAPER);
        label.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("options." + category.key() + ".name")));
        inventory.setItem(labelSlot, label);
        List<String> choices = category.choices();
        for (int i = 0; i < choices.size() && firstChoiceSlot + i < inventory.getSize(); i++) {
            String choice = choices.get(i);
            int votes = extras.count(category, choice);
            ItemStack icon = ItemStack.of(category.icon(choice), Math.max(1, Math.min(64, votes)));
            icon.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("options." + category.key() + "." + choice)));
            List<Component> lore = List.of(
                    herald.render("options.menu-votes", Placeholder.unparsed("votes", String.valueOf(votes))),
                    herald.render(choice.equals(mine) ? "options.menu-yours" : "options.menu-click"));
            icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
            if (choice.equals(mine)) {
                icon.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            int slot = firstChoiceSlot + i;
            inventory.setItem(slot, icon);
            slots.put(slot, new Choice(category, choice));
        }
    }

    @Override
    public void click(Player player, int slot) {
        Choice choice = slots.get(slot);
        if (choice != null) {
            extras.vote(player, choice.category(), choice.choice());
        }
    }
}
