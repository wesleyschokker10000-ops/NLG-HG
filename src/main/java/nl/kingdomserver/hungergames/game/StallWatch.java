package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.PluginConfig;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Antistalling: als er nog maar een paar spelers over zijn, gaat wie te lang op dezelfde plek
 * blijft staan oplichten, en hoort iedereen waar hij zit.
 */
final class StallWatch {

    private static final int WARNING_BEFORE = 10;

    private final Game game;
    private final Map<UUID, Location> anchors = new HashMap<>();
    private final Map<UUID, Integer> still = new HashMap<>();
    private final Set<UUID> exposed = new HashSet<>();

    StallWatch(Game game) {
        this.game = game;
    }

    void reset() {
        anchors.clear();
        still.clear();
        exposed.clear();
    }

    /** Elke seconde. */
    void tick() {
        PluginConfig.AntiStalling settings = game.settings().antiStalling();
        int alive = game.aliveCount();
        if (!settings.enabled() || !game.pvpActive() || alive < 2 || alive > settings.maxPlayers()) {
            reset();
            return;
        }
        double radiusSquared = (double) settings.radius() * settings.radius();
        for (Tribute tribute : game.alive()) {
            Player player = tribute.player();
            if (player == null) {
                continue;
            }
            UUID uuid = tribute.uuid();
            Location here = player.getLocation();
            Location anchor = anchors.get(uuid);
            if (anchor == null || !anchor.getWorld().equals(here.getWorld()) || anchor.distanceSquared(here) > radiusSquared) {
                anchors.put(uuid, here.clone());
                still.put(uuid, 0);
                if (exposed.remove(uuid)) {
                    game.herald().actionBar(player, "stall.cleared");
                }
                continue;
            }
            int seconds = still.merge(uuid, 1, Integer::sum);
            if (seconds == settings.seconds() - WARNING_BEFORE) {
                game.herald().actionBar(player, "stall.warning", Placeholder.unparsed("seconds", String.valueOf(WARNING_BEFORE)));
            }
            if (seconds < settings.seconds()) {
                continue;
            }
            player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 40, 0, false, false, false));
            game.herald().actionBar(player, "stall.you");
            if (exposed.add(uuid)) {
                game.herald().broadcast(game.onlinePlayers(), "stall.exposed",
                        Placeholder.component("player", game.displayName(tribute)),
                        Placeholder.unparsed("x", String.valueOf(here.getBlockX())),
                        Placeholder.unparsed("z", String.valueOf(here.getBlockZ())));
            }
        }
    }
}
