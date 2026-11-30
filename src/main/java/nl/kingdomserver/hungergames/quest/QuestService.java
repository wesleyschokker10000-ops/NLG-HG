package nl.kingdomserver.hungergames.quest;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.progression.AchievementService;
import nl.kingdomserver.hungergames.progression.CrateService;
import nl.kingdomserver.hungergames.progression.DailyStreakService;
import nl.kingdomserver.hungergames.progression.LevelService;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.storage.Database;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Dagelijkse en wekelijkse opdrachten met Coins, Strijdpunten en XP,
 * Alles-Klaar bonussen én dagelijkse Quest Rerolls.
 */
public final class QuestService {

    /** Een opdracht die nu actief is, met de periode waarin hij telt en het slot (0..N-1). */
    public record ActiveQuest(PluginConfig.QuestDefinition definition, String period, boolean weekly, int slot) {

        String key() {
            return period + ":" + definition.id();
        }
    }

    public record Progress(int value, boolean done) {
    }

    private final Database database;
    private final ConfigService config;
    private final PointsService points;
    private final CoinService coins;
    private final LevelService levels;
    private final DailyStreakService streaks;
    private final AchievementService achievements;
    private final CrateService crates;
    private final Herald herald;
    private final SoundPalette sounds;
    private final Logger logger;
    private final Map<UUID, Map<String, Progress>> cache = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> bonuses = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, String>> rerolls = new ConcurrentHashMap<>();

    public QuestService(Database database, ConfigService config, PointsService points, CoinService coins,
                        LevelService levels, DailyStreakService streaks, AchievementService achievements,
                        CrateService crates, Herald herald, SoundPalette sounds, Logger logger) {
        this.database = database;
        this.config = config;
        this.points = points;
        this.coins = coins;
        this.levels = levels;
        this.streaks = streaks;
        this.achievements = achievements;
        this.crates = crates;
        this.herald = herald;
        this.sounds = sounds;
        this.logger = logger;
    }

    private PluginConfig.Quests settings() {
        return config.config().quests();
    }

    public boolean enabled() {
        PluginConfig.Quests quests = settings();
        return quests.enabled() && (!active(null).isEmpty());
    }

    public List<ActiveQuest> active() {
        return active(null);
    }

    /** Actieve opdrachten voor een speler (rekening houdend met eventuele daily rerolls). */
    public List<ActiveQuest> active(UUID uuid) {
        PluginConfig.Quests quests = settings();
        if (!quests.enabled()) {
            return List.of();
        }
        LocalDate today = LocalDate.now();
        String day = QuestPeriods.dailyKey(today);
        String week = QuestPeriods.weeklyKey(today);
        Map<String, String> playerRerolls = uuid == null ? Map.of() : rerolls.getOrDefault(uuid, Map.of());
        Map<String, PluginConfig.QuestDefinition> dailyById = new HashMap<>();
        for (PluginConfig.QuestDefinition def : quests.daily()) {
            dailyById.put(def.id(), def);
        }

        List<ActiveQuest> list = new ArrayList<>();
        List<PluginConfig.QuestDefinition> baseDaily = QuestPeriods.pick(quests.daily(), quests.dailyCount(), day);
        for (int i = 0; i < baseDaily.size(); i++) {
            String overrideId = playerRerolls.get(day + ":" + i);
            PluginConfig.QuestDefinition chosen = overrideId != null && dailyById.containsKey(overrideId)
                    ? dailyById.get(overrideId) : baseDaily.get(i);
            list.add(new ActiveQuest(chosen, day, false, i));
        }
        List<PluginConfig.QuestDefinition> baseWeekly = QuestPeriods.pick(quests.weekly(), quests.weeklyCount(), week);
        for (int i = 0; i < baseWeekly.size(); i++) {
            list.add(new ActiveQuest(baseWeekly.get(i), week, true, i));
        }
        return list;
    }

    public boolean hasBonus(UUID uuid, boolean weekly) {
        LocalDate today = LocalDate.now();
        String period = weekly ? QuestPeriods.weeklyKey(today) : QuestPeriods.dailyKey(today);
        Set<String> set = bonuses.get(uuid);
        return set != null && set.contains(period);
    }

    public boolean hasFreeReroll(UUID uuid) {
        return streaks.hasFreeRerollToday(uuid);
    }

    public int rerollCost() {
        return settings().rerollCost();
    }

    public PluginConfig.QuestBonus bonusConfig(boolean weekly) {
        return weekly ? settings().weeklyBonus() : settings().dailyBonus();
    }

    public void load(UUID uuid) {
        LocalDate today = LocalDate.now();
        String day = QuestPeriods.dailyKey(today);
        String week = QuestPeriods.weeklyKey(today);
        String questTable = database.table(Database.QUESTS);
        String bonusTable = database.table(Database.QUEST_BONUSES);
        String rerollTable = database.table(Database.QUEST_REROLLS);
        cache.putIfAbsent(uuid, new ConcurrentHashMap<>());
        bonuses.putIfAbsent(uuid, ConcurrentHashMap.newKeySet());
        rerolls.putIfAbsent(uuid, new ConcurrentHashMap<>());
        database.run(connection -> {
            Map<String, Progress> loaded = new HashMap<>();
            try (PreparedStatement st = connection.prepareStatement(
                    "SELECT period, quest, progress, done FROM " + questTable + " WHERE uuid = ? AND (period = ? OR period = ?)")) {
                st.setString(1, uuid.toString());
                st.setString(2, day);
                st.setString(3, week);
                try (ResultSet rows = st.executeQuery()) {
                    while (rows.next()) {
                        loaded.put(rows.getString(1) + ":" + rows.getString(2), new Progress(rows.getInt(3), rows.getInt(4) != 0));
                    }
                }
            }
            Map<String, Progress> live = cache.get(uuid);
            if (live != null) {
                loaded.forEach((key, stored) -> live.merge(key, stored,
                        (now, old) -> new Progress(now.value() + old.value(), now.done() || old.done())));
            }
            Set<String> bonusSet = bonuses.get(uuid);
            if (bonusSet != null) {
                try (PreparedStatement st = connection.prepareStatement(
                        "SELECT period FROM " + bonusTable + " WHERE uuid = ? AND (period = ? OR period = ?)")) {
                    st.setString(1, uuid.toString());
                    st.setString(2, day);
                    st.setString(3, week);
                    try (ResultSet rows = st.executeQuery()) {
                        while (rows.next()) {
                            bonusSet.add(rows.getString(1));
                        }
                    }
                }
            }
            Map<String, String> rerollMap = rerolls.get(uuid);
            if (rerollMap != null) {
                try (PreparedStatement st = connection.prepareStatement(
                        "SELECT slot, quest FROM " + rerollTable + " WHERE uuid = ? AND period = ?")) {
                    st.setString(1, uuid.toString());
                    st.setString(2, day);
                    try (ResultSet rows = st.executeQuery()) {
                        while (rows.next()) {
                            rerollMap.put(day + ":" + rows.getInt(1), rows.getString(2));
                        }
                    }
                }
            }
        }).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon de opdrachten van " + uuid + " niet laden", error);
            return null;
        });
    }

    public void unload(UUID uuid) {
        cache.remove(uuid);
        bonuses.remove(uuid);
        rerolls.remove(uuid);
    }

    public Progress progress(UUID uuid, ActiveQuest quest) {
        Map<String, Progress> map = cache.get(uuid);
        Progress progress = map == null ? null : map.get(quest.key());
        return progress == null ? new Progress(0, false) : progress;
    }

    /** Ruilt een nog niet afgeronde daily opdracht om (1e per dag gratis, daarna Coins). */
    public boolean rerollDaily(Player player, ActiveQuest target) {
        if (target.weekly()) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        if (progress(uuid, target).done()) {
            return false;
        }
        List<ActiveQuest> current = active(uuid);
        Set<String> activeIds = new HashSet<>();
        for (ActiveQuest q : current) {
            if (!q.weekly()) {
                activeIds.add(q.definition().id());
            }
        }
        List<PluginConfig.QuestDefinition> pool = settings().daily().stream()
                .filter(def -> !activeIds.contains(def.id()))
                .toList();
        if (pool.isEmpty()) {
            herald.send(player, "quest.reroll-none");
            sounds.play(player, SoundPalette.Cue.DENIED);
            return false;
        }
        boolean free = hasFreeReroll(uuid);
        int cost = rerollCost();
        if (!free && cost > 0) {
            if (coins.balance(uuid) < cost) {
                herald.send(player, "shop.too-few-coins",
                        Placeholder.unparsed("price", String.valueOf(cost)),
                        Placeholder.unparsed("total", String.valueOf(coins.balance(uuid))));
                sounds.play(player, SoundPalette.Cue.DENIED);
                return false;
            }
            coins.add(player, -cost);
        } else {
            streaks.markFreeRerollUsed(uuid);
        }
        PluginConfig.QuestDefinition picked = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        String day = target.period();
        rerolls.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).put(day + ":" + target.slot(), picked.id());
        String rerollTable = database.table(Database.QUEST_REROLLS);
        database.run(connection -> {
            try (PreparedStatement st = connection.prepareStatement(database.dialect().upsertQuestReroll(rerollTable))) {
                st.setString(1, uuid.toString());
                st.setString(2, day);
                st.setInt(3, target.slot());
                st.setString(4, picked.id());
                st.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon quest reroll niet opslaan", error);
            return null;
        });
        herald.send(player, "quest.rerolled", Placeholder.component("quest", name(picked)));
        sounds.play(player, SoundPalette.Cue.KINGDOM_SELECT);
        return true;
    }

    /**
     * Telt iets mee voor opdrachten ÉN prestaties (achievements) van deze speler.
     */
    public void record(Player player, PluginConfig.QuestType type, int amount, String kingdom) {
        if (amount <= 0 || player == null) {
            return;
        }
        if (achievements != null) {
            achievements.record(player, type, amount);
        }
        UUID uuid = player.getUniqueId();
        Map<String, Progress> map = cache.get(uuid);
        if (map == null) {
            return;
        }
        boolean dailyCompletedNow = false;
        boolean weeklyCompletedNow = false;
        List<ActiveQuest> currentQuests = active(uuid);
        for (ActiveQuest quest : currentQuests) {
            PluginConfig.QuestDefinition definition = quest.definition();
            if (definition.type() != type) {
                continue;
            }
            if (type == PluginConfig.QuestType.KINGDOM_WIN && !definition.kingdom().isEmpty() && !definition.kingdom().equals(kingdom)) {
                continue;
            }
            Progress old = map.getOrDefault(quest.key(), new Progress(0, false));
            if (old.done()) {
                continue;
            }
            int value = type == PluginConfig.QuestType.KILL_STREAK ? Math.max(old.value(), amount) : old.value() + amount;
            value = Math.min(value, definition.goal());
            boolean done = value >= definition.goal();
            Progress updated = new Progress(value, done);
            map.put(quest.key(), updated);
            save(uuid, quest, updated);
            if (done) {
                if (definition.points() > 0) {
                    points.add(player, definition.points());
                }
                if (definition.coins() > 0) {
                    coins.reward(player, definition.coins());
                }
                if (definition.xp() > 0) {
                    levels.addXp(player, definition.xp());
                }
                herald.send(player, quest.weekly() ? "quest.completed-weekly" : "quest.completed",
                        Placeholder.component("quest", name(definition)),
                        Placeholder.unparsed("points", String.valueOf(definition.points())),
                        Placeholder.unparsed("coins", String.valueOf(definition.coins())),
                        Placeholder.unparsed("xp", String.valueOf(definition.xp())));
                sounds.play(player, SoundPalette.Cue.CROWN);
                if (quest.weekly()) {
                    weeklyCompletedNow = true;
                } else {
                    dailyCompletedNow = true;
                }
            }
        }
        if (dailyCompletedNow) {
            checkCompletionBonus(player, currentQuests, false);
        }
        if (weeklyCompletedNow) {
            checkCompletionBonus(player, currentQuests, true);
        }
    }

    private void checkCompletionBonus(Player player, List<ActiveQuest> currentQuests, boolean weekly) {
        UUID uuid = player.getUniqueId();
        List<ActiveQuest> group = currentQuests.stream().filter(q -> q.weekly() == weekly).toList();
        if (group.isEmpty()) {
            return;
        }
        String period = group.getFirst().period();
        Set<String> bonusSet = bonuses.computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet());
        if (bonusSet.contains(period)) {
            return;
        }
        for (ActiveQuest q : group) {
            if (!progress(uuid, q).done()) {
                return;
            }
        }
        bonusSet.add(period);
        String bonusTable = database.table(Database.QUEST_BONUSES);
        database.run(connection -> {
            try (PreparedStatement st = connection.prepareStatement(database.dialect().insertQuestBonus(bonusTable))) {
                st.setString(1, uuid.toString());
                st.setString(2, period);
                st.executeUpdate();
            }
        });
        PluginConfig.QuestBonus bonus = bonusConfig(weekly);
        if (bonus.coins() > 0) {
            coins.reward(player, bonus.coins());
        }
        if (bonus.points() > 0) {
            points.add(player, bonus.points());
        }
        if (bonus.xp() > 0) {
            levels.addXp(player, bonus.xp());
        }
        if (bonus.keys() > 0) {
            crates.giveKeys(player, bonus.keys());
        }
        String keysSuffix = bonus.keys() > 0 ? " + " + bonus.keys() + " Sleutel" : "";
        herald.send(player, "quest.bonus-earned",
                Placeholder.unparsed("type", weekly ? "week" : "dag"),
                Placeholder.unparsed("coins", String.valueOf(bonus.coins())),
                Placeholder.unparsed("points", String.valueOf(bonus.points())),
                Placeholder.unparsed("xp", String.valueOf(bonus.xp())),
                Placeholder.unparsed("keys", keysSuffix));
        sounds.play(player, SoundPalette.Cue.CROWN);
    }

    public Component name(PluginConfig.QuestDefinition definition) {
        return herald.parse(definition.name(), Placeholder.unparsed("goal", String.valueOf(definition.goal())));
    }

    private void save(UUID uuid, ActiveQuest quest, Progress progress) {
        String table = database.table(Database.QUESTS);
        database.run(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(database.dialect().upsertQuest(table))) {
                statement.setString(1, uuid.toString());
                statement.setString(2, quest.period());
                statement.setString(3, quest.definition().id());
                statement.setInt(4, progress.value());
                statement.setInt(5, progress.done() ? 1 : 0);
                statement.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon de voortgang van opdracht " + quest.definition().id() + " niet opslaan", error);
            return null;
        });
    }
}
