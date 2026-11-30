package nl.kingdomserver.hungergames.stats;

import nl.kingdomserver.hungergames.storage.Database;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Overwinningen, kills en aantal strijders per kingdom. Alles staat in een cache die bij het
 * opstarten één keer geladen wordt; nieuwe getallen worden async opgeteld in de database.
 */
public final class KingdomStatsService {

    public record KingdomStats(String kingdom, int wins, int kills, int players) {

        KingdomStats plus(int wins, int kills, int players) {
            return new KingdomStats(kingdom, this.wins + wins, this.kills + kills, this.players + players);
        }
    }

    private final Database database;
    private final Logger logger;
    private final Map<String, KingdomStats> cache = new ConcurrentHashMap<>();

    public KingdomStatsService(Database database, Logger logger) {
        this.database = database;
        this.logger = logger;
    }

    public void load() {
        String table = database.table(Database.KINGDOM_STATS);
        database.run(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT kingdom, wins, kills, players FROM " + table);
                 ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    KingdomStats stats = new KingdomStats(rows.getString(1), rows.getInt(2), rows.getInt(3), rows.getInt(4));
                    cache.merge(stats.kingdom(), stats, (loaded, live) -> live.plus(loaded.wins(), loaded.kills(), loaded.players()));
                }
            }
        }).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon de kingdomstatistieken niet laden", error);
            return null;
        });
    }

    public void add(String kingdom, int wins, int kills, int players) {
        if (kingdom == null || (wins == 0 && kills == 0 && players == 0)) {
            return;
        }
        cache.merge(kingdom, new KingdomStats(kingdom, wins, kills, players), (old, extra) -> old.plus(wins, kills, players));
        String table = database.table(Database.KINGDOM_STATS);
        database.run(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(database.dialect().addKingdomStats(table))) {
                statement.setString(1, kingdom);
                statement.setInt(2, wins);
                statement.setInt(3, kills);
                statement.setInt(4, players);
                statement.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon de statistieken van kingdom " + kingdom + " niet opslaan", error);
            return null;
        });
    }

    public KingdomStats get(String kingdom) {
        return cache.getOrDefault(kingdom, new KingdomStats(kingdom, 0, 0, 0));
    }

    /** Kingdoms op volgorde van overwinningen, daarna kills. */
    public List<KingdomStats> ranking() {
        List<KingdomStats> list = new ArrayList<>(cache.values());
        list.sort(Comparator.comparingInt(KingdomStats::wins).reversed()
                .thenComparing(Comparator.comparingInt(KingdomStats::kills).reversed())
                .thenComparing(KingdomStats::kingdom));
        return list;
    }
}
