package nl.kingdomserver.hungergames.ui;

import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * Basis voor de menu's van het Toernooi. Alle klikken in een menu worden geannuleerd
 * en doorgegeven aan {@link #click}.
 */
public abstract class MenuHolder implements InventoryHolder {

    protected Inventory inventory;

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /** Opnieuw opbouwen terwijl het menu open is. */
    public abstract void render();

    public abstract void click(Player player, int slot);

    /** Klik met het soort klik erbij; standaard maakt het soort niet uit. */
    public void click(Player player, int slot, org.bukkit.event.inventory.ClickType type) {
        click(player, slot);
    }

    public void open(Player player) {
        render();
        player.openInventory(inventory);
    }
}
