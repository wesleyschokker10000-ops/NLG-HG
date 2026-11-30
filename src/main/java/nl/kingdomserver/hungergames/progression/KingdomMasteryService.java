package nl.kingdomserver.hungergames.progression;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.kingdom.Kingdom;
import nl.kingdomserver.hungergames.kingdom.KingdomRegistry;
import nl.kingdomserver.hungergames.quest.QuestPeriods;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.KingdomStatsService;
import nl.kingdomserver.hungergames.storage.Database;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Persoonlijke Kingdom Mastery (Brons -> Meester per kingdom) + Wekelijkse Kingdom Oorlog stand.
 */
public final class KingdomMasteryService {

    public record Entry(int xp, int wins, int games) {
        public static Entry empty() {
            return new Entry(0, 0, 0);
        }
    }

    private final Database database;
    private final ConfigService config;
    private final CoinService coins;
    private final Supplier<KingdomRegistry> kingdoms;
    private final Herald herald;
    private final SoundPalette sounds;
    private final Logger logger;
    private final ConcurrentHashMap<UUID, Map<String, Entry>> masteryCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, KingdomStatsService.KingdomStats> weeklyCache = new ConcurrentHashMap<>();
    private volatile String cachedWeek = "";

    public KingdomMasteryService(Database database, ConfigService config, CoinService coins,
                                 Supplier<KingdomRegistry> kingdoms, Herald herald, SoundPalette sounds, Logger logger) {
        this.database = database;
        this.config = config;
        this.coins = coins;
        this.kingdoms = kingdoms;
        this.herald = herald;
        this.sounds = sounds;
        this.logger = logger;
    }

    public boolean enabled() {
        return config.config().progression().kingdomMastery().enabled();
    }

    public String currentWeek() {
        return QuestPeriods.weeklyKey(LocalDate.now());
    }

    public void loadWeekly() {
        String week = currentWeek();
        cachedWeek = week;
        String table = database.table(Database.WEEKLY_KINGDOMS);
        database.supply(connection -> {
            Map<String, KingdomStatsService.KingdomStats> map = new ConcurrentHashMap<>();
            try (PreparedStatement st = connection.prepareStatement("SELECT kingdom, wins, kills, players FROM " + table + " WHERE week = ?")) {
                st.setString(1, week);
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) {
                        String id = rs.getString(1);
                        map.put(id, new KingdomStatsService.KingdomStats(id, rs.getInt(2), rs.getInt(3), rs.getInt(4)));
                    }
                }
            }
            return map;
        }).thenAccept(map -> {
            weeklyCache.clear();
            weeklyCache.putAll(map);
        }).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon wekelijkse kingdom-stand niet laden", error);
            return null;
        });
    }

    public void load(UUID uuid) {
        String table = database.table(Database.KINGDOM_MASTERY);
        masteryCache.putIfAbsent(uuid, new ConcurrentHashMap<>());
        database.supply(connection -> {
            Map<String, Entry> map = new ConcurrentHashMap<>();
            try (PreparedStatement st = connection.prepareStatement("SELECT kingdom, xp, wins, games FROM " + table + " WHERE uuid = ?")) {
                st.setString(1, uuid.toString());
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) {
                        map.put(rs.getString(1), new Entry(rs.getInt(2), rs.getInt(3), rs.getInt(4)));
                    }
                }
            }
            return map;
        }).thenAccept(loaded -> masteryCache.put(uuid, loaded)).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon kingdom mastery van " + uuid + " niet laden", error);
            return null;
        });
    }

    public void unload(UUID uuid) {
        masteryCache.remove(uuid);
    }

    public Entry masteryOf(UUID uuid, String kingdomId) {
        Map<String, Entry> map = masteryCache.get(uuid);
        return map == null ? Entry.empty() : map.getOrDefault(kingdomId, Entry.empty());
    }

    public Optional<PluginConfig.MasteryTier> currentTier(int xp) {
        PluginConfig.MasteryTier best = null;
        for (PluginConfig.MasteryTier tier : config.config().progression().kingdomMastery().tiers()) {
            if (xp >= tier.xp()) {
                best = tier;
            }
        }
        return Optional.ofNullable(best);
    }

    public Optional<PluginConfig.MasteryTier> nextTier(int xp) {
        for (PluginConfig.MasteryTier tier : config.config().progression().kingdomMastery().tiers()) {
            if (xp < tier.xp()) {
                return Optional.of(tier);
            }
        }
        return Optional.empty();
    }

    /** Voegt persoonlijke Kingdom Mastery XP toe en kent mijlpaal-Coins toe bij een nieuw niveau. */
    public void recordPersonal(Player player, String kingdomId, int xpAdd, int winsAdd, int gamesAdd) {
        if (!enabled() || player == null || kingdomId == null || kingdomId.isBlank()) {
            return;
        }
        UUID uuid = player.getUniqueId();
        Map<String, Entry> map = masteryCache.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>());
        Entry old = map.getOrDefault(kingdomId, Entry.empty());
        int beforeXp = old.xp();
        int afterXp = beforeXp + Math.max(0, xpAdd);
        map.put(kingdomId, new Entry(afterXp, old.wins() + winsAdd, old.games() + gamesAdd));

        String table = database.table(Database.KINGDOM_MASTERY);
        database.run(connection -> {
            try (PreparedStatement st = connection.prepareStatement(database.dialect().addKingdomMastery(table))) {
                st.setString(1, uuid.toString());
                st.setString(2, kingdomId);
                st.setInt(3, Math.max(0, xpAdd));
                st.setInt(4, winsAdd);
                st.setInt(5, gamesAdd);
                st.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon kingdom mastery niet opslaan", error);
            return null;
        });

        // Check of er nieuwe mastery-tiers bereikt zijn
        for (PluginConfig.MasteryTier tier : config.config().progression().kingdomMastery().tiers()) {
            if (beforeXp < tier.xp() && afterXp >= tier.xp()) {
                if (tier.coins() > 0) {
                    coins.add(player, tier.coins());
                }
                Component kingdomName = kingdoms.get().get(kingdomId).map(Kingdom::name).orElse(Component.text(kingdomId));
                herald.send(player, "mastery.rank-up",
                        Placeholder.component("tier", herald.parse(tier.name())),
                        Placeholder.component("kingdom", kingdomName),
                        Placeholder.unparsed("coins", String.valueOf(tier.coins())));
                sounds.play(player, SoundPalette.Cue.CROWN);
            }
        }
    }

    /** Voegt wins/kills/spelers toe aan de wekelijkse Kingdom Oorlog stand. */
    public void recordWeekly(String kingdomId, int wins, int kills, int players) {
        if (kingdomId == null || kingdomId.isBlank()) {
            return;
        }
        String week = currentWeek();
        if (!week.equals(cachedWeek)) {
            weeklyCache.clear();
            cachedWeek = week;
        }
        weeklyCache.merge(kingdomId, new KingdomStatsService.KingdomStats(kingdomId, wins, kills, players),
                (a, b) -> new KingdomStatsService.KingdomStats(kingdomId, a.wins() + b.wins(), a.kills() + b.kills(), a.players() + b.players()));
        String table = database.table(Database.WEEKLY_KINGDOMS);
        database.run(connection -> {
            try (PreparedStatement st = connection.prepareStatement(database.dialect().addWeeklyKingdom(table))) {
                st.setString(1, week);
                st.setString(2, kingdomId);
                st.setInt(3, wins);
                st.setInt(4, kills);
                st.setInt(5, players);
                st.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon wekelijkse kingdom-stats niet opslaan", error);
            return null;
        });
    }

    /** Ranglijst van de Wekelijkse Kingdom Oorlog (meeste wins, daarna kills). */
    public List<KingdomStatsService.KingdomStats> weeklyRanking() {
        String week = currentWeek();
        if (!week.equals(cachedWeek)) {
            weeklyCache.clear();
            cachedWeek = week;
        }
        List<KingdomStatsService.KingdomStats> list = new ArrayList<>(weeklyCache.values());
        list.sort(Comparator.comparingInt(KingdomStatsService.KingdomStats::wins).reversed()
                .thenComparingInt(KingdomStatsService.KingdomStats::kills).reversed()
                .thenComparing(KingdomStatsService.KingdomStats::kingdom));
        return list;
    }
}
