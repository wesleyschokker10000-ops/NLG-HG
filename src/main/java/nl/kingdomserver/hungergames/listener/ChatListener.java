package nl.kingdomserver.hungergames.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.cosmetic.PrefixFormatter;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Verwerkt de serverchat met LuckPerms-prefix, optionele winkel-prefix, kingdom-prefix en chatkleur.
 */
public final class ChatListener implements Listener {

    private final ConfigService config;
    private final PrefixFormatter formatter;

    public ChatListener(ConfigService config, PrefixFormatter formatter) {
        this.config = config;
        this.formatter = formatter;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!config.config().chat().enabled()) {
            return;
        }
        event.renderer((source, sourceDisplayName, message, viewer) -> formatter.formatChat(source, message));
    }
}
