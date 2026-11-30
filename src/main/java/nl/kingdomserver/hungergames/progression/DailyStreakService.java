package nl.kingdomserver.hungergames.progression;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.storage.Database;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 7-dagen Daily Login Streak (/daily) + bijhouden of de gratis dagelijkse quest-reroll al gebruikt is.
 */
public final class DailyStreakService {

    public record State(int streak, String lastDate, String rerollDate) {
        public static State empty() {
            return new State(0, "", "");
        }
    }

    private final Database database;
    private final ConfigService config;
    private final CoinService coins;
    private final PointsService points;
    private final LevelService levels;
    private final BoosterService boosters;
    private final Herald herald;
    private final SoundPalette sounds;
    private final Logger logger;
    private final ConcurrentHashMap<UUID, State> cache = new ConcurrentHashMap<>();
    private volatile BiConsumer<Player, Integer> keyGiver = (p, a) -> {};

    public DailyStreakService(Database database, ConfigService config, CoinService coins, PointsService points,
                              LevelService levels, BoosterService boosters, Herald herald, SoundPalette sounds, Logger logger) {
        this.database = database;
        this.config = config;
        this.coins = coins;
        this.points = points;
        this.levels = levels;
        this.boosters = boosters;
        this.herald = herald;
        this.sounds = sounds;
        this.logger = logger;
    }

    public void keyGiver(BiConsumer<Player, Integer> keyGiver) {
        this.keyGiver = keyGiver != null ? keyGiver : (p, a) -> {};
    }

    public void load(UUID uuid) {
        String table = database.table(Database.DAILY_STREAKS);
        database.supply(connection -> {
            try (PreparedStatement st = connection.prepareStatement("SELECT streak, last_date, reroll_date FROM " + table + " WHERE uuid = ?")) {
                st.setString(1, uuid.toString());
                try (ResultSet rs = st.executeQuery()) {
                    if (rs.next()) {
                        return new State(Math.max(0, rs.getInt(1)), rs.getString(2), rs.getString(3));
                    }
                    return State.empty();
                }
            }
        }).thenAccept(state -> cache.put(uuid, state)).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon daily streak van " + uuid + " niet laden", error);
            return null;
        });
    }

    public void unload(UUID uuid) {
        cache.remove(uuid);
    }

    public State state(UUID uuid) {
        return cache.getOrDefault(uuid, State.empty());
    }

    public int streak(UUID uuid) {
        return state(uuid).streak();
    }

    public boolean canClaimToday(UUID uuid) {
        return !LocalDate.now().toString().equals(state(uuid).lastDate());
    }

    public boolean hasFreeRerollToday(UUID uuid) {
        return !LocalDate.now().toString().equals(state(uuid).rerollDate());
    }

    public void markFreeRerollUsed(UUID uuid) {
        State old = state(uuid);
        State updated = new State(old.streak(), old.lastDate(), LocalDate.now().toString());
        cache.put(uuid, updated);
        save(uuid, updated);
    }

    /** Welke dag (1..days.size()) de speler als volgende claimt. */
    public int nextClaimDay(UUID uuid) {
        List<PluginConfig.DailyStreakDay> days = config.config().quests().dailyStreak().days();
        int cycle = Math.max(1, days.size());
        State s = state(uuid);
        LocalDate today = LocalDate.now();
        int nextStreak = computeNextStreak(s.streak(), s.lastDate(), today);
        return ((nextStreak - 1) % cycle) + 1;
    }

    public static int computeNextStreak(int currentStreak, String lastDateRaw, LocalDate today) {
        if (lastDateRaw == null || lastDateRaw.isBlank()) {
            return 1;
        }
        try {
            LocalDate last = LocalDate.parse(lastDateRaw);
            if (last.equals(today)) {
                return Math.max(1, currentStreak);
            }
            if (last.plusDays(1).equals(today)) {
                return currentStreak + 1;
            }
        } catch (RuntimeException ignored) {
            // ongeldige datum -> opnieuw beginnen op dag 1
        }
        return 1;
    }

    /** Claimt de dagelijkse beloning voor vandaag. */
    public boolean claim(Player player) {
        PluginConfig.DailyStreakConfig cfg = config.config().quests().dailyStreak();
        if (!cfg.enabled()) {
            herald.send(player, "daily.disabled");
            return false;
        }
        UUID uuid = player.getUniqueId();
        State old = state(uuid);
        LocalDate today = LocalDate.now();
        if (today.toString().equals(old.lastDate())) {
            herald.send(player, "daily.already-claimed", Placeholder.unparsed("streak", String.valueOf(old.streak())));
            sounds.play(player, SoundPalette.Cue.DENIED);
            return false;
        }
        int newStreak = computeNextStreak(old.streak(), old.lastDate(), today);
        State updated = new State(newStreak, today.toString(), old.rerollDate());
        cache.put(uuid, updated);
        save(uuid, updated);

        List<PluginConfig.DailyStreakDay> days = cfg.days();
        int dayIndex = (newStreak - 1) % days.size();
        PluginConfig.DailyStreakDay reward = days.get(dayIndex);

        if (reward.coins() > 0) {
            coins.reward(player, reward.coins());
        }
        if (reward.points() > 0) {
            points.add(player, reward.points());
        }
        if (reward.xp() > 0) {
            levels.addXp(player, reward.xp());
        }
        if (reward.keys() > 0) {
            keyGiver.accept(player, reward.keys());
        }
        if (reward.boosterMinutes() > 0) {
            boosters.activate(player, reward.boosterMinutes(), 2.0);
        }
        herald.send(player, "daily.reward-claimed",
                Placeholder.unparsed("day", String.valueOf(reward.day())),
                Placeholder.unparsed("coins", String.valueOf(reward.coins())),
                Placeholder.unparsed("points", String.valueOf(reward.points())),
                Placeholder.unparsed("xp", String.valueOf(reward.xp())));
        sounds.play(player, SoundPalette.Cue.CROWN);
        return true;
    }

    private void save(UUID uuid, State state) {
        String table = database.table(Database.DAILY_STREAKS);
        database.run(connection -> {
            try (PreparedStatement st = connection.prepareStatement(database.dialect().upsertDailyStreak(table))) {
                st.setString(1, uuid.toString());
                st.setInt(2, state.streak());
                st.setString(3, state.lastDate());
                st.setString(4, state.rerollDate());
                st.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon daily streak van " + uuid + " niet opslaan", error);
            return null;
        });
    }
}
