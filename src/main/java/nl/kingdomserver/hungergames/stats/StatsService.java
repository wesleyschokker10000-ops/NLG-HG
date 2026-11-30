package nl.kingdomserver.hungergames.stats;

import nl.kingdomserver.hungergames.storage.Database;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Statistieken per strijder. Online spelers staan in een cache (voor placeholders);
 * wijzigingen gaan als optelling naar de database, altijd async.
 */
public final class StatsService {

    public enum TopType {
        WINS("wins"), KILLS("kills"), DEATHS("deaths"), CHESTS("chests_opened");

        private final String column;

        TopType(String column) {
            this.column = column;
        }
    }

    public record TopEntry(String name, int value) {
    }

    private record CachedTop(List<TopEntry> entries, long at) {
    }

    private static final long TOP_CACHE_MILLIS = 60_000L;

    private final Database database;
    private final Logger logger;
    private final Map<UUID, PlayerStats> cache = new ConcurrentHashMap<>();
    private final Map<TopType, CachedTop> topCache = new ConcurrentHashMap<>();

    public StatsService(Database database, Logger logger) {
        this.database = database;
        this.logger = logger;
    }

    public void load(UUID uuid, String name) {
        fetch(uuid).thenAccept(stats -> cache.put(uuid, stats.orElse(PlayerStats.empty(uuid, name))))
                .exceptionally(error -> {
                    logger.log(Level.WARNING, "Kon statistieken van " + name + " niet laden", error);
                    return null;
                });
    }

    public void unload(UUID uuid) {
        cache.remove(uuid);
    }

    public Optional<PlayerStats> cached(UUID uuid) {
        return Optional.ofNullable(cache.get(uuid));
    }

    /** Telt de bijdrage van één toernooi op bij de totalen. */
    public void record(UUID uuid, String name, StatsDelta delta) {
        if (delta.isEmpty()) {
            return;
        }
        cache.computeIfPresent(uuid, (key, stats) -> stats.plus(delta, name));
        String table = database.table(Database.STATS);
        database.run(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(database.dialect().upsertStats(table))) {
                statement.setString(1, uuid.toString());
                statement.setString(2, name);
                statement.setInt(3, delta.wins());
                statement.setInt(4, delta.kills());
                statement.setInt(5, delta.deaths());
                statement.setInt(6, delta.gamesPlayed());
                statement.setInt(7, delta.longestSurvival());
                statement.setInt(8, delta.chestsOpened());
                statement.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon statistieken van " + name + " niet opslaan", error);
            return null;
        });
        topCache.clear();
    }

    private CompletableFuture<Optional<PlayerStats>> fetch(UUID uuid) {
        String table = database.table(Database.STATS);
        return database.supply(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM " + table + " WHERE uuid = ?")) {
                statement.setString(1, uuid.toString());
                try (ResultSet result = statement.executeQuery()) {
                    return result.next() ? Optional.of(read(result)) : Optional.empty();
                }
            }
        });
    }

    /** Zoekt statistieken op naam (eerst in de cache, anders in de database). */
    public CompletableFuture<Optional<PlayerStats>> lookup(String name) {
        for (PlayerStats stats : cache.values()) {
            if (stats.name().equalsIgnoreCase(name)) {
                return CompletableFuture.completedFuture(Optional.of(stats));
            }
        }
        String table = database.table(Database.STATS);
        return database.supply(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM " + table + " WHERE LOWER(name) = ? LIMIT 1")) {
                statement.setString(1, name.toLowerCase(Locale.ROOT));
                try (ResultSet result = statement.executeQuery()) {
                    return result.next() ? Optional.of(read(result)) : Optional.empty();
                }
            }
        });
    }

    public CompletableFuture<List<TopEntry>> top(TopType type, int limit) {
        CachedTop cached = topCache.get(type);
        if (cached != null && System.currentTimeMillis() - cached.at() < TOP_CACHE_MILLIS) {
            return CompletableFuture.completedFuture(cached.entries());
        }
        String table = database.table(Database.STATS);
        return database.supply(connection -> {
            List<TopEntry> entries = new ArrayList<>();
            String sql = "SELECT name, " + type.column + " FROM " + table + " WHERE " + type.column + " > 0 ORDER BY "
                    + type.column + " DESC, name ASC LIMIT ?";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, limit);
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        entries.add(new TopEntry(result.getString(1), result.getInt(2)));
                    }
                }
            }
            List<TopEntry> immutable = List.copyOf(entries);
            topCache.put(type, new CachedTop(immutable, System.currentTimeMillis()));
            return immutable;
        });
    }

    private static PlayerStats read(ResultSet result) throws SQLException {
        return new PlayerStats(
                UUID.fromString(result.getString("uuid")),
                result.getString("name"),
                result.getInt("wins"),
                result.getInt("kills"),
                result.getInt("deaths"),
                result.getInt("games_played"),
                result.getInt("longest_survival"),
                result.getInt("chests_opened"));
    }
}
