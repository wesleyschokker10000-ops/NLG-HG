package nl.kingdomserver.hungergames.stats;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.storage.Database;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Strijdpunten: verdiend met meedoen, kills en winst, en uitgegeven aan klassen.
 * Online spelers staan in een cache; de database is leidend bij een aankoop.
 */
public final class PointsService {

    /** Saldo, ontgrendelde klassen en hun upgrade-niveaus van een online speler. */
    public record Account(int points, Set<String> unlocked, Map<String, Integer> levels) {
    }

    public enum PurchaseResult { BOUGHT, ALREADY_OWNED, TOO_FEW_POINTS, FAILED }

    public record TopEntry(String name, int value) {
    }

    private static final long TOP_CACHE_MILLIS = 60_000L;

    private final Database database;
    private final Tasks tasks;
    private final Herald herald;
    private final Logger logger;
    private final ConcurrentHashMap<UUID, Account> cache = new ConcurrentHashMap<>();
    private volatile List<TopEntry> top = List.of();
    private volatile long topAt;

    public PointsService(Database database, Tasks tasks, Herald herald, Logger logger) {
        this.database = database;
        this.tasks = tasks;
        this.herald = herald;
        this.logger = logger;
    }

    public void load(UUID uuid) {
        fetch(uuid).thenAccept(account -> cache.put(uuid, account)).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon Strijdpunten van " + uuid + " niet laden", error);
            return null;
        });
    }

    public void unload(UUID uuid) {
        cache.remove(uuid);
    }

    public int balance(UUID uuid) {
        Account account = cache.get(uuid);
        return account == null ? 0 : account.points();
    }

    public boolean owns(UUID uuid, String kit) {
        Account account = cache.get(uuid);
        return account != null && account.unlocked().contains(kit);
    }

    /** Punten erbij (ook negatief voor beheer), met een melding aan de speler. */
    public void add(Player player, int amount) {
        UUID uuid = player.getUniqueId();
        cache.computeIfPresent(uuid, (key, account) -> new Account(Math.max(0, account.points() + amount), account.unlocked(), account.levels()));
        String table = database.table(Database.POINTS);
        database.run(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(database.dialect().addPoints(table))) {
                statement.setString(1, uuid.toString());
                statement.setInt(2, amount);
                statement.executeUpdate();
            }
            if (amount < 0) {
                try (PreparedStatement clamp = connection.prepareStatement("UPDATE " + table + " SET points = 0 WHERE uuid = ? AND points < 0")) {
                    clamp.setString(1, uuid.toString());
                    clamp.executeUpdate();
                }
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon Strijdpunten van " + player.getName() + " niet opslaan", error);
            return null;
        });
        if (amount > 0) {
            herald.actionBar(player, "points.earned", Placeholder.unparsed("amount", String.valueOf(amount)),
                    Placeholder.unparsed("total", String.valueOf(balance(uuid))));
        }
    }

    /** Koopt een klasse. Het antwoord komt op de main thread binnen. */
    public CompletableFuture<PurchaseResult> purchase(Player player, String kit, int price) {
        UUID uuid = player.getUniqueId();
        if (owns(uuid, kit)) {
            return CompletableFuture.completedFuture(PurchaseResult.ALREADY_OWNED);
        }
        if (balance(uuid) < price) {
            return CompletableFuture.completedFuture(PurchaseResult.TOO_FEW_POINTS);
        }
        String points = database.table(Database.POINTS);
        String unlocks = database.table(Database.UNLOCKS);
        CompletableFuture<PurchaseResult> result = new CompletableFuture<>();
        database.supply(connection -> {
            boolean autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                int changed;
                try (PreparedStatement pay = connection.prepareStatement(
                        "UPDATE " + points + " SET points = points - ? WHERE uuid = ? AND points >= ?")) {
                    pay.setInt(1, price);
                    pay.setString(2, uuid.toString());
                    pay.setInt(3, price);
                    changed = price == 0 ? 1 : pay.executeUpdate();
                }
                if (changed == 0) {
                    connection.rollback();
                    return PurchaseResult.TOO_FEW_POINTS;
                }
                try (PreparedStatement unlock = connection.prepareStatement(database.dialect().insertUnlock(unlocks))) {
                    unlock.setString(1, uuid.toString());
                    unlock.setString(2, kit);
                    unlock.executeUpdate();
                }
                connection.commit();
                return PurchaseResult.BOUGHT;
            } catch (java.sql.SQLException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(autoCommit);
            }
        }).whenComplete((outcome, error) -> tasks.main().execute(() -> {
            if (error != null) {
                logger.log(Level.SEVERE, "Aankoop van klasse " + kit + " door " + player.getName() + " mislukte", error);
                result.complete(PurchaseResult.FAILED);
                return;
            }
            if (outcome == PurchaseResult.BOUGHT) {
                cache.computeIfPresent(uuid, (key, account) -> {
                    Set<String> unlocked = new HashSet<>(account.unlocked());
                    unlocked.add(kit);
                    return new Account(Math.max(0, account.points() - price), Set.copyOf(unlocked), account.levels());
                });
            }
            result.complete(outcome);
        }));
        return result;
    }

    /** Upgrade-niveau van een gekochte klasse (0 = basis). */
    public int level(UUID uuid, String kit) {
        Account account = cache.get(uuid);
        return account == null ? 0 : account.levels().getOrDefault(kit, 0);
    }

    /**
     * Koopt het volgende upgrade-niveau. Lukt alleen als het niveau in de database nog
     * {@code current} is, zodat dubbel klikken nooit twee keer betaalt.
     */
    public CompletableFuture<PurchaseResult> upgrade(Player player, String kit, int current, int price) {
        UUID uuid = player.getUniqueId();
        if (level(uuid, kit) != current) {
            return CompletableFuture.completedFuture(PurchaseResult.ALREADY_OWNED);
        }
        if (balance(uuid) < price) {
            return CompletableFuture.completedFuture(PurchaseResult.TOO_FEW_POINTS);
        }
        String points = database.table(Database.POINTS);
        String levels = database.table(Database.KIT_LEVELS);
        CompletableFuture<PurchaseResult> result = new CompletableFuture<>();
        database.supply(connection -> {
            boolean autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                int stored = 0;
                try (PreparedStatement select = connection.prepareStatement("SELECT level FROM " + levels + " WHERE uuid = ? AND kit = ?")) {
                    select.setString(1, uuid.toString());
                    select.setString(2, kit);
                    try (ResultSet rows = select.executeQuery()) {
                        if (rows.next()) {
                            stored = rows.getInt(1);
                        }
                    }
                }
                if (stored != current) {
                    connection.rollback();
                    return PurchaseResult.ALREADY_OWNED;
                }
                if (price > 0) {
                    try (PreparedStatement pay = connection.prepareStatement(
                            "UPDATE " + points + " SET points = points - ? WHERE uuid = ? AND points >= ?")) {
                        pay.setInt(1, price);
                        pay.setString(2, uuid.toString());
                        pay.setInt(3, price);
                        if (pay.executeUpdate() == 0) {
                            connection.rollback();
                            return PurchaseResult.TOO_FEW_POINTS;
                        }
                    }
                }
                try (PreparedStatement set = connection.prepareStatement(database.dialect().setKitLevel(levels))) {
                    set.setString(1, uuid.toString());
                    set.setString(2, kit);
                    set.setInt(3, current + 1);
                    set.executeUpdate();
                }
                connection.commit();
                return PurchaseResult.BOUGHT;
            } catch (java.sql.SQLException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(autoCommit);
            }
        }).whenComplete((outcome, error) -> tasks.main().execute(() -> {
            if (error != null) {
                logger.log(Level.SEVERE, "Upgrade van klasse " + kit + " door " + player.getName() + " mislukte", error);
                result.complete(PurchaseResult.FAILED);
                return;
            }
            if (outcome == PurchaseResult.BOUGHT) {
                cache.computeIfPresent(uuid, (key, account) -> {
                    Map<String, Integer> updated = new HashMap<>(account.levels());
                    updated.put(kit, current + 1);
                    return new Account(Math.max(0, account.points() - price), account.unlocked(), Map.copyOf(updated));
                });
            }
            result.complete(outcome);
        }));
        return result;
    }

    /** Spelers met de meeste Strijdpunten (een minuut gecachet). */
    public CompletableFuture<List<TopEntry>> top(int limit) {
        List<TopEntry> cached = top;
        if (System.currentTimeMillis() - topAt < TOP_CACHE_MILLIS && cached.size() >= limit) {
            return CompletableFuture.completedFuture(cached.subList(0, limit));
        }
        String points = database.table(Database.POINTS);
        String stats = database.table(Database.STATS);
        return database.supply(connection -> {
            List<TopEntry> entries = new ArrayList<>();
            String sql = "SELECT COALESCE(s.name, '?'), p.points FROM " + points + " p LEFT JOIN " + stats
                    + " s ON s.uuid = p.uuid WHERE p.points > 0 ORDER BY p.points DESC LIMIT ?";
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

    /** Saldo van een (eventueel offline) speler, voor /toernooi punten. */
    public CompletableFuture<Integer> lookup(UUID uuid) {
        Account account = cache.get(uuid);
        if (account != null) {
            return CompletableFuture.completedFuture(account.points());
        }
        return fetch(uuid).thenApply(Account::points);
    }

    public Optional<Account> cached(UUID uuid) {
        return Optional.ofNullable(cache.get(uuid));
    }

    private CompletableFuture<Account> fetch(UUID uuid) {
        String points = database.table(Database.POINTS);
        String unlocks = database.table(Database.UNLOCKS);
        String kitLevels = database.table(Database.KIT_LEVELS);
        return database.supply(connection -> {
            int balance = 0;
            try (PreparedStatement statement = connection.prepareStatement("SELECT points FROM " + points + " WHERE uuid = ?")) {
                statement.setString(1, uuid.toString());
                try (ResultSet result = statement.executeQuery()) {
                    if (result.next()) {
                        balance = result.getInt(1);
                    }
                }
            }
            Set<String> unlocked = new HashSet<>();
            try (PreparedStatement statement = connection.prepareStatement("SELECT kit FROM " + unlocks + " WHERE uuid = ?")) {
                statement.setString(1, uuid.toString());
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        unlocked.add(result.getString(1));
                    }
                }
            }
            Map<String, Integer> levels = new HashMap<>();
            try (PreparedStatement statement = connection.prepareStatement("SELECT kit, level FROM " + kitLevels + " WHERE uuid = ?")) {
                statement.setString(1, uuid.toString());
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        levels.put(result.getString(1), result.getInt(2));
                    }
                }
            }
            return new Account(balance, Set.copyOf(unlocked), Map.copyOf(levels));
        });
    }
}
