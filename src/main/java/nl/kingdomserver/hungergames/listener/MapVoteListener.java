package nl.kingdomserver.hungergames.listener;

import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.ui.HotbarItems;
import nl.kingdomserver.hungergames.util.Tasks;
import nl.kingdomserver.hungergames.vote.MapVoteService;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * De Map Selector: openen met rechtsklik, niet weg te gooien of te verplaatsen.
 * Bij inloggen en respawnen gaat iedereen naar de Wachtzaal uit spawn.waiting-room (of de lobby),
 * zodat hij meedoet met de volgende stemming.
 */
public final class MapVoteListener implements Listener {

    private final MapVoteService votes;
    private final HotbarItems items;
    private final ArenaManager arenas;
    private final ConfigService config;
    private final Tasks tasks;

    public MapVoteListener(MapVoteService votes, HotbarItems items, ArenaManager arenas, ConfigService config, Tasks tasks) {
        this.votes = votes;
        this.items = items;
        this.arenas = arenas;
        this.config = config;
        this.tasks = tasks;
    }

    private boolean selector(ItemStack item) {
        return items.type(item).filter(type -> type == HotbarItems.Type.MAP_SELECTOR).isPresent();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // na het eventuele herstel van een onderbroken toernooi
        tasks.later(() -> {
            Location spawn = spawn();
            if (player.isOnline() && spawn != null && arenas.gameOf(player).isEmpty()) {
                player.teleport(spawn);
            }
        }, 20L);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Location spawn = spawn();
        if (spawn != null && arenas.gameOf(event.getPlayer()).isEmpty()) {
            event.setRespawnLocation(spawn);
        }
    }

    private Location spawn() {
        return arenas.spawn(config.config().spawnWaitingRoom());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() == Action.PHYSICAL || !selector(event.getItem())) {
            return;
        }
        event.setCancelled(true);
        if (event.getAction().isRightClick()) {
            votes.openMenu(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDrop(PlayerDropItemEvent event) {
        if (selector(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (selector(event.getMainHandItem()) || selector(event.getOffHandItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent event) {
        boolean hotbarSwap = event.getHotbarButton() >= 0
                && selector(event.getWhoClicked().getInventory().getItem(event.getHotbarButton()));
        if (selector(event.getCurrentItem()) || selector(event.getCursor()) || hotbarSwap) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(this::selector);
    }
}
