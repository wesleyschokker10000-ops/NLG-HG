package nl.kingdomserver.hungergames.listener;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.command.JoinFeedback;
import nl.kingdomserver.hungergames.command.Permissions;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.ui.SignService;
import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Locale;
import java.util.Optional;

/**
 * Toegangsborden: plaatsen (beheerders), klikken om in te schrijven, en sluipend breken om te verwijderen.
 */
public final class SignListener implements Listener {

    private static final String SIGN_TAG = "[toernooi]";

    private final ArenaManager arenas;
    private final SignService signs;
    private final JoinFeedback joins;
    private final Herald herald;
    private final Tasks tasks;

    public SignListener(ArenaManager arenas, SignService signs, JoinFeedback joins, Herald herald, Tasks tasks) {
        this.arenas = arenas;
        this.signs = signs;
        this.joins = joins;
        this.herald = herald;
        this.tasks = tasks;
    }

    private static String plain(Component component) {
        return component == null ? "" : PlainTextComponentSerializer.plainText().serialize(component).trim();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreate(SignChangeEvent event) {
        if (!plain(event.line(0)).equalsIgnoreCase(SIGN_TAG)) {
            return;
        }
        Player player = event.getPlayer();
        if (!Permissions.has(player, Permissions.ADMIN)) {
            event.line(0, Component.empty());
            return;
        }
        String name = plain(event.line(1)).toLowerCase(Locale.ROOT);
        if (!arenas.exists(name)) {
            herald.send(player, "general.unknown-arena", Placeholder.unparsed("arena", name));
            return;
        }
        signs.register(event.getBlock(), name);
        herald.send(player, "admin.sign-created", Placeholder.unparsed("arena", name));
        // de tekst uit dit event wordt pas na het event op het bord gezet
        arenas.arena(name).ifPresent(arena -> tasks.later(() -> arenas.refreshSigns(arena), 1L));
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || block == null || !(block.getState(false) instanceof Sign)) {
            return;
        }
        Optional<String> arena = signs.arenaAt(block);
        if (arena.isEmpty()) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!Permissions.has(player, Permissions.PLAY)) {
            return;
        }
        arenas.arena(arena.get()).ifPresentOrElse(
                found -> joins.join(player, found),
                () -> herald.send(player, "general.unknown-arena", Placeholder.unparsed("arena", arena.get())));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (signs.arenaAt(block).isEmpty()) {
            return;
        }
        Player player = event.getPlayer();
        if (Permissions.has(player, Permissions.ADMIN) && player.isSneaking()) {
            signs.unregister(block);
            herald.send(player, "admin.sign-removed");
            return;
        }
        event.setCancelled(true);
        if (Permissions.has(player, Permissions.ADMIN)) {
            herald.send(player, "admin.sign-break-hint");
        }
    }
}
