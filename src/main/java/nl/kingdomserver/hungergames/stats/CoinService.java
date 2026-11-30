package nl.kingdomserver.hungergames.stats;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.storage.Database;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Coin systeem: verdiend met kills, wins, deelname en weektoernooien,
 * en besteedbaar in de Lobby Winkel (chatkleuren, prefixen, arrow trails en effecten).
 */
public final class CoinService {

    public record TopEntry(String name, int value) {
    }

    private static final long TOP_CACHE_MILLIS = 60_000L;

    private final Database database;
    private final Tasks tasks;
    private final Herald herald;
    private final Logger logger;
    private final ConcurrentHashMap<UUID, Integer> cache = new ConcurrentHashMap<>();
    private volatile List<TopEntry> top = List.of();
    private volatile long topAt;
    private volatile java.util.function.ToDoubleFunction<UUID> rewardMultiplier = uuid -> 1.0;

    public CoinService(Database database, Tasks tasks, Herald herald, Logger logger) {
        this.database = database;
        this.tasks = tasks;
        this.herald = herald;
        this.logger = logger;
    }

    public void rewardMultiplier(java.util.function.ToDoubleFunction<UUID> multiplier) {
        this.rewardMultiplier = multiplier != null ? multiplier : uuid -> 1.0;
    }

    /** Telt verdiende coins op met eventuele Prestige-, Booster- en Dubbel-Weekend-multiplier. */
    public void reward(Player player, int baseAmount) {
        if (baseAmount <= 0) {
            return;
        }
        double mult = Math.max(1.0, rewardMultiplier.applyAsDouble(player.getUniqueId()));
        add(player, (int) Math.round(baseAmount * mult));
    }

    public void load(UUID uuid) {
        fetch(uuid).thenAccept(balance -> cache.put(uuid, balance)).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon Coins van " + uuid + " niet laden", error);
            return null;
        });
    }

    public void unload(UUID uuid) {
        cache.remove(uuid);
    }

    public int balance(UUID uuid) {
        return cache.getOrDefault(uuid, 0);
    }

    /** Telt coins op bij het saldo van een speler (ook negatief voor beheer). */
    public void add(Player player, int amount) {
        if (amount == 0) {
            return;
        }
        UUID uuid = player.getUniqueId();
        int updated = cache.merge(uuid, Math.max(0, amount), (old, add) -> Math.max(0, old + amount));
        String table = database.table(Database.COINS);
        database.run(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(database.dialect().addCoins(table))) {
                statement.setString(1, uuid.toString());
                statement.setInt(2, amount);
                statement.executeUpdate();
            }
            if (amount < 0) {
                try (PreparedStatement clamp = connection.prepareStatement("UPDATE " + table + " SET coins = 0 WHERE uuid = ? AND coins < 0")) {
                    clamp.setString(1, uuid.toString());
                    clamp.executeUpdate();
                }
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon Coins van " + player.getName() + " niet opslaan", error);
            return null;
        });
        topAt = 0;
        if (amount > 0) {
            herald.send(player, "coins.earned",
                    Placeholder.unparsed("amount", String.valueOf(amount)),
                    Placeholder.unparsed("total", String.valueOf(updated)));
        }
    }

    /** Stelt het coins-saldo exact in (voor beheer). */
    public void set(Player player, int amount) {
        int clamped = Math.max(0, amount);
        UUID uuid = player.getUniqueId();
        cache.put(uuid, clamped);
        String table = database.table(Database.COINS);
        database.run(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(database.dialect().setCoins(table))) {
                statement.setString(1, uuid.toString());
                statement.setInt(2, clamped);
                statement.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon Coins van " + player.getName() + " niet instellen", error);
            return null;
        });
        topAt = 0;
    }

    /** Past de lokale cache aan na een succesvolle database-transactie (zoals een winkelaankoop). */
    public void deductCached(UUID uuid, int price) {
        if (price > 0) {
            cache.computeIfPresent(uuid, (key, old) -> Math.max(0, old - price));
            topAt = 0;
        }
    }

    public CompletableFuture<Integer> lookup(UUID uuid) {
        Integer cached = cache.get(uuid);
        if (cached != null) {
            return CompletableFuture.completedFuture(cached);
        }
        return fetch(uuid);
    }

    public CompletableFuture<List<TopEntry>> top(int limit) {
        List<TopEntry> cached = top;
        if (System.currentTimeMillis() - topAt < TOP_CACHE_MILLIS && cached.size() >= limit) {
            return CompletableFuture.completedFuture(cached.subList(0, limit));
        }
        String coins = database.table(Database.COINS);
        String stats = database.table(Database.STATS);
        return database.supply(connection -> {
            List<TopEntry> entries = new ArrayList<>();
            String sql = "SELECT COALESCE(s.name, '?'), c.coins FROM " + coins + " c LEFT JOIN " + stats
                    + " s ON s.uuid = c.uuid WHERE c.coins > 0 ORDER BY c.coins DESC LIMIT ?";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, limit);
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        entries.add(new TopEntry(rows.getString(1), rows.getInt(2)));
                    }
                }
            }
            List<TopEntry> immutable = List.copyOf(entries);
            if (immutable.size() >= top.size()) {
                top = immutable;
                topAt = System.currentTimeMillis();
            }
            return immutable;
        });
    }

    private CompletableFuture<Integer> fetch(UUID uuid) {
        String table = database.table(Database.COINS);
        return database.supply(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT coins FROM " + table + " WHERE uuid = ?")) {
                statement.setString(1, uuid.toString());
                try (ResultSet result = statement.executeQuery()) {
                    return result.next() ? Math.max(0, result.getInt(1)) : 0;
                }
            }
        });
    }

    public Database database() {
        return database;
    }

    public Tasks tasks() {
        return tasks;
    }
}
