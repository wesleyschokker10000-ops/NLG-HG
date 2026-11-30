package nl.kingdomserver.hungergames.listener;

import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.command.Permissions;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Locale;
import java.util.Optional;

/**
 * Tijdens een toernooi zijn alleen commands uit de whitelist toegestaan
 * (dus geen /spawn, /tp of roleplay-commands).
 */
public final class CommandWhitelistListener implements Listener {

    private final ArenaManager arenas;
    private final Herald herald;
    private final SoundPalette sounds;

    public CommandWhitelistListener(ArenaManager arenas, Herald herald, SoundPalette sounds) {
        this.arenas = arenas;
        this.herald = herald;
        this.sounds = sounds;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        Optional<Game> game = arenas.gameOf(player);
        if (game.isEmpty() || Permissions.has(player, Permissions.BYPASS)) {
            return;
        }
        String label = label(event.getMessage());
        if (!game.get().settings().commandWhitelist().contains(label)) {
            event.setCancelled(true);
            herald.send(player, "command.blocked");
            sounds.play(player, SoundPalette.Cue.DENIED);
        }
    }

    /** "/Minecraft:TP x" wordt "tp". */
    static String label(String message) {
        String trimmed = message.startsWith("/") ? message.substring(1) : message;
        int space = trimmed.indexOf(' ');
        String label = (space < 0 ? trimmed : trimmed.substring(0, space)).toLowerCase(Locale.ROOT);
        int colon = label.indexOf(':');
        return colon >= 0 ? label.substring(colon + 1) : label;
    }
}
