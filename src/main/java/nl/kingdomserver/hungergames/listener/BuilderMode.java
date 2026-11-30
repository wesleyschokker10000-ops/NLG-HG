package nl.kingdomserver.hungergames.listener;

import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bouwen en breken staat buiten de toernooien standaard uit. Staf zet het per persoon aan met
 * /buildermode aan. In een lopend toernooi gelden de regels van het toernooi zelf.
 */
public final class BuilderMode implements Listener {

    private final ArenaManager arenas;
    private final Herald herald;
    private final Set<UUID> builders = ConcurrentHashMap.newKeySet();

    public BuilderMode(ArenaManager arenas, Herald herald) {
        this.arenas = arenas;
        this.herald = herald;
    }

    public boolean active(Player player) {
        return builders.contains(player.getUniqueId());
    }

    public void set(Player player, boolean on) {
        if (on) {
            builders.add(player.getUniqueId());
        } else {
            builders.remove(player.getUniqueId());
        }
        herald.send(player, on ? "builder.on" : "builder.off");
    }

    private void check(Player player, Cancellable event) {
        if (player == null || active(player) || arenas.gameOf(player).isPresent()) {
            return;
        }
        event.setCancelled(true);
        herald.actionBar(player, "builder.denied");
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        check(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        check(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEmpty(PlayerBucketEmptyEvent event) {
        check(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFill(PlayerBucketFillEvent event) {
        check(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent event) {
        check(event.getPlayer(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        if (event.getRemover() instanceof Player player) {
            check(player, event);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        builders.remove(event.getPlayer().getUniqueId());
    }
}
