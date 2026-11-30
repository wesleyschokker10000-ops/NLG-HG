package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.game.Tribute;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Het menu van het toeschouwerskompas: een hoofd per levende strijder.
 */
public final class SpectatorMenu extends MenuHolder {

    private final Game game;
    private final List<UUID> targets = new ArrayList<>();

    public SpectatorMenu(Game game) {
        this.game = game;
        int rows = Math.max(1, Math.min(6, (int) Math.ceil(game.aliveCount() / 9.0)));
        this.inventory = Bukkit.createInventory(this, rows * 9, game.services().herald().render("spectator.menu-title"));
    }

    @Override
    public void render() {
        Herald herald = game.services().herald();
        inventory.clear();
        targets.clear();
        for (Tribute tribute : game.alive()) {
            Player player = tribute.player();
            if (player == null || targets.size() >= inventory.getSize()) {
                continue;
            }
            ItemStack head = ItemStack.of(Material.PLAYER_HEAD);
            head.editMeta(SkullMeta.class, meta -> meta.setOwningPlayer(player));
            head.setData(DataComponentTypes.ITEM_NAME, game.displayName(tribute));
            head.setData(DataComponentTypes.LORE, ItemLore.lore(herald.renderList("spectator.entry-lore",
                            Placeholder.component("kingdom", game.kingdomName(tribute.uuid())),
                            Placeholder.unparsed("health", String.format(Locale.ROOT, "%.1f", player.getHealth() / 2.0)),
                            Placeholder.unparsed("kills", String.valueOf(tribute.kills())))
                    .stream().map(ItemFactory::plain).toList()));
            inventory.setItem(targets.size(), head);
            targets.add(tribute.uuid());
        }
    }

    @Override
    public void click(Player player, int slot) {
        if (slot < 0 || slot >= targets.size()) {
            return;
        }
        player.closeInventory();
        if (!game.spectate(player, targets.get(slot))) {
            game.services().herald().send(player, "spectator.no-target");
        }
    }
}
