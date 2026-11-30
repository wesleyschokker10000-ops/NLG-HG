package nl.kingdomserver.hungergames.progression;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.storage.Database;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Eenmalige & getierde Prestaties (Achievements) in /prestaties.
 */
public final class AchievementService {

    public record Progress(int value, boolean done) {
    }

    private final Database database;
    private final ConfigService config;
    private final CoinService coins;
    private final LevelService levels;
    private final Herald herald;
    private final SoundPalette sounds;
    private final Logger logger;
    private final ConcurrentHashMap<UUID, Map<String, Progress>> cache = new ConcurrentHashMap<>();

    public AchievementService(Database database, ConfigService config, CoinService coins, LevelService levels,
                              Herald herald, SoundPalette sounds, Logger logger) {
        this.database = database;
        this.config = config;
        this.coins = coins;
        this.levels = levels;
        this.herald = herald;
        this.sounds = sounds;
        this.logger = logger;
    }

    public boolean enabled() {
        PluginConfig.AchievementsConfig cfg = config.config().progression().achievements();
        return cfg.enabled() && !cfg.list().isEmpty();
    }

    public List<PluginConfig.AchievementDefinition> all() {
        return config.config().progression().achievements().list();
    }

    public Progress progress(UUID uuid, String id) {
        Map<String, Progress> map = cache.get(uuid);
        if (map == null) {
            return new Progress(0, false);
        }
        return map.getOrDefault(id, new Progress(0, false));
    }

    public int completedCount(UUID uuid) {
        Map<String, Progress> map = cache.get(uuid);
        if (map == null) {
            return 0;
        }
        int count = 0;
        for (PluginConfig.AchievementDefinition def : all()) {
            Progress p = map.get(def.id());
            if (p != null && p.done()) {
                count++;
            }
        }
        return count;
    }

    public void load(UUID uuid) {
        String table = database.table(Database.ACHIEVEMENTS);
        cache.putIfAbsent(uuid, new ConcurrentHashMap<>());
        database.supply(connection -> {
            Map<String, Progress> map = new ConcurrentHashMap<>();
            try (PreparedStatement st = connection.prepareStatement("SELECT achievement, progress, done FROM " + table + " WHERE uuid = ?")) {
                st.setString(1, uuid.toString());
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) {
                        map.put(rs.getString(1), new Progress(rs.getInt(2), rs.getInt(3) != 0));
                    }
                }
            }
            return map;
        }).thenAccept(loaded -> {
            Map<String, Progress> live = cache.get(uuid);
            if (live != null) {
                loaded.forEach((k, v) -> live.merge(k, v, (a, b) -> new Progress(Math.max(a.value(), b.value()), a.done() || b.done())));
            }
        }).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon prestaties van " + uuid + " niet laden", error);
            return null;
        });
    }

    public void unload(UUID uuid) {
        cache.remove(uuid);
    }

    /** Werkt alle bijbehorende prestaties bij voor een speler. */
    public void record(Player player, PluginConfig.QuestType type, int amount) {
        if (!enabled() || amount <= 0 || player == null) {
            return;
        }
        Map<String, Progress> map = cache.get(player.getUniqueId());
        if (map == null) {
            return;
        }
        for (PluginConfig.AchievementDefinition def : all()) {
            if (def.type() != type) {
                continue;
            }
            Progress old = map.getOrDefault(def.id(), new Progress(0, false));
            if (old.done()) {
                continue;
            }
            int value = type == PluginConfig.QuestType.KILL_STREAK
                    ? Math.max(old.value(), amount)
                    : old.value() + amount;
            value = Math.min(value, def.goal());
            boolean done = value >= def.goal();
            Progress updated = new Progress(value, done);
            map.put(def.id(), updated);
            save(player.getUniqueId(), def.id(), updated);
            if (done) {
                if (def.coins() > 0) {
                    coins.reward(player, def.coins());
                }
                if (def.xp() > 0) {
                    levels.addXp(player, def.xp());
                }
                herald.send(player, "achievement.unlocked",
                        Placeholder.component("name", herald.parse(def.name())),
                        Placeholder.unparsed("coins", String.valueOf(def.coins())),
                        Placeholder.unparsed("xp", String.valueOf(def.xp())));
                sounds.play(player, SoundPalette.Cue.CROWN);
            }
        }
    }

    private void save(UUID uuid, String id, Progress progress) {
        String table = database.table(Database.ACHIEVEMENTS);
        database.run(connection -> {
            try (PreparedStatement st = connection.prepareStatement(database.dialect().upsertAchievement(table))) {
                st.setString(1, uuid.toString());
                st.setString(2, id);
                st.setInt(3, progress.value());
                st.setInt(4, progress.done() ? 1 : 0);
                st.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon prestatie " + id + " niet opslaan", error);
            return null;
        });
    }
}
