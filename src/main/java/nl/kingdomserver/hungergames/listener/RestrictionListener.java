package nl.kingdomserver.hungergames.listener;

import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.game.Tribute;
import nl.kingdomserver.hungergames.ui.HotbarItems;
import nl.kingdomserver.hungergames.ui.MenuHolder;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.InventoryHolder;

import java.util.Optional;

/**
 * Wie in de Wachtzaal staat, of als Toeschouwer rondzweeft, kan niets beïnvloeden:
 * geen items oppakken of laten vallen, geen kisten openen, niets aanraken.
 */
public final class RestrictionListener implements Listener {

    private final ArenaManager arenas;
    private final HotbarItems items;

    public RestrictionListener(ArenaManager arenas, HotbarItems items) {
        this.arenas = arenas;
        this.items = items;
    }

    /** Waiting of gevallen: deze speler mag niets aanraken. */
    private boolean restricted(Player player) {
        Optional<Game> game = arenas.gameOf(player);
        if (game.isEmpty()) {
            return false;
        }
        Optional<Tribute> tribute = game.get().tribute(player.getUniqueId());
        if (tribute.isEmpty()) {
            return false;
        }
        return tribute.get().isFallen() || game.get().state().isLobby() || tribute.get().status() == Tribute.Status.JOINING;
    }

    private boolean participating(Player player) {
        return arenas.gameOf(player).isPresent();
    }

    private void cancelIfRestricted(Player player, Cancellable event) {
        if (restricted(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (restricted(event.getPlayer()) || items.type(event.getItemDrop().getItemStack()).isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) {
            cancelIfRestricted(player, event);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        cancelIfRestricted(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !participating(player)) {
            return;
        }
        if (event.getInventory().getHolder(false) instanceof MenuHolder) {
            return;
        }
        if (restricted(player) || items.type(event.getCurrentItem()).isPresent() || items.type(event.getCursor()).isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && restricted(player)
                && !(event.getInventory().getHolder(false) instanceof MenuHolder)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player) || !restricted(player)) {
            return;
        }
        InventoryHolder holder = event.getInventory().getHolder(false);
        if (!(holder instanceof MenuHolder) && holder != player) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL || event.getAction() == Action.RIGHT_CLICK_BLOCK || event.getAction() == Action.LEFT_CLICK_BLOCK) {
            if (restricted(event.getPlayer()) && items.type(event.getItem()).isEmpty()) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        cancelIfRestricted(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        cancelIfRestricted(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() instanceof Player player) {
            cancelIfRestricted(player, event);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (event.getHitEntity() instanceof Player player) {
            cancelIfRestricted(player, event);
        }
    }
}
