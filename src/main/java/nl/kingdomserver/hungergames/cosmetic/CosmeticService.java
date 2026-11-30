package nl.kingdomserver.hungergames.cosmetic;

import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.storage.Database;
import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Beheert ontgrendelde en actieve cosmetics per speler (chatkleur, optionele prefix, arrow trail, kill- en win-effecten).
 * Alle reads voor chat/tab zijn lock-free via een ConcurrentHashMap-cache.
 */
public final class CosmeticService {

    public enum PurchaseResult { BOUGHT, ALREADY_OWNED, TOO_FEW_COINS, FAILED }

    public record Profile(Map<CosmeticCategory, Set<String>> unlocked, Map<CosmeticCategory, String> equipped) {
        static Profile empty() {
            return new Profile(new EnumMap<>(CosmeticCategory.class), new EnumMap<>(CosmeticCategory.class));
        }

        public boolean owns(CosmeticCategory category, String id) {
            Set<String> set = unlocked.get(category);
            return set != null && set.contains(id);
        }

        public String active(CosmeticCategory category) {
            return equipped.get(category);
        }
    }

    private final Database database;
    private final Tasks tasks;
    private final CoinService coins;
    private final Supplier<CosmeticRegistry> registry;
    private final Logger logger;
    private final ConcurrentHashMap<UUID, Profile> cache = new ConcurrentHashMap<>();
    private volatile Consumer<Player> onVisualChange = player -> {};

    public CosmeticService(Database database, Tasks tasks, CoinService coins, Supplier<CosmeticRegistry> registry, Logger logger) {
        this.database = database;
        this.tasks = tasks;
        this.coins = coins;
        this.registry = registry;
        this.logger = logger;
    }

    /** Callback wanneer prefix of visuele cosmetic verandert (bijv. om tab-prefix direct bij te werken). */
    public void onVisualChange(Consumer<Player> callback) {
        this.onVisualChange = callback != null ? callback : player -> {};
    }

    public CosmeticRegistry registry() {
        return registry.get();
    }

    public void load(UUID uuid) {
        fetch(uuid).thenAccept(profile -> cache.put(uuid, profile)).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon cosmetics van " + uuid + " niet laden", error);
            return null;
        });
    }

    public void unload(UUID uuid) {
        cache.remove(uuid);
    }

    public boolean owns(UUID uuid, CosmeticRegistry.Item item) {
        if (item.free()) {
            return true;
        }
        Profile profile = cache.get(uuid);
        return profile != null && profile.owns(item.category(), item.id());
    }

    public Optional<String> equippedId(UUID uuid, CosmeticCategory category) {
        Profile profile = cache.get(uuid);
        return profile == null ? Optional.empty() : Optional.ofNullable(profile.active(category));
    }

    public Optional<CosmeticRegistry.Item> equipped(UUID uuid, CosmeticCategory category) {
        return equippedId(uuid, category).flatMap(id -> registry.get().get(category, id));
    }

    /** Zet een cosmetic aan (moet al in bezit of gratis zijn). */
    public void equip(Player player, CosmeticRegistry.Item item) {
        UUID uuid = player.getUniqueId();
        cache.compute(uuid, (key, existing) -> {
            Profile base = existing == null ? Profile.empty() : existing;
            Map<CosmeticCategory, String> updated = new EnumMap<>(CosmeticCategory.class);
            updated.putAll(base.equipped());
            updated.put(item.category(), item.id());
            return new Profile(base.unlocked(), updated);
        });
        String table = database.table(Database.COSMETICS);
        database.run(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(database.dialect().upsertCosmetic(table))) {
                statement.setString(1, uuid.toString());
                statement.setString(2, item.category().id());
                statement.setString(3, item.id());
                statement.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon cosmetic van " + player.getName() + " niet opslaan", error);
            return null;
        });
        onVisualChange.accept(player);
    }

    /** Zet een cosmetic uit (bijv. optionele prefix of chatkleur terug naar standaard). */
    public void unequip(Player player, CosmeticCategory category) {
        UUID uuid = player.getUniqueId();
        cache.computeIfPresent(uuid, (key, base) -> {
            Map<CosmeticCategory, String> updated = new EnumMap<>(CosmeticCategory.class);
            updated.putAll(base.equipped());
            updated.remove(category);
            return new Profile(base.unlocked(), updated);
        });
        String table = database.table(Database.COSMETICS);
        database.run(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("DELETE FROM " + table + " WHERE uuid = ? AND category = ?")) {
                statement.setString(1, uuid.toString());
                statement.setString(2, category.id());
                statement.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon cosmetic van " + player.getName() + " niet uitzetten", error);
            return null;
        });
        onVisualChange.accept(player);
    }

    /** Ontgrendelt een cosmetic gratis (bijv. uit een Mystery Crate of mijlpaal). */
    public void grantFree(Player player, CosmeticRegistry.Item item) {
        UUID uuid = player.getUniqueId();
        cache.compute(uuid, (key, existing) -> {
            Profile base = existing == null ? Profile.empty() : existing;
            Map<CosmeticCategory, Set<String>> updated = new EnumMap<>(CosmeticCategory.class);
            base.unlocked().forEach((cat, set) -> updated.put(cat, new HashSet<>(set)));
            updated.computeIfAbsent(item.category(), k -> new HashSet<>()).add(item.id());
            return new Profile(updated, base.equipped());
        });
        String unlocksTable = database.table(Database.COSMETIC_UNLOCKS);
        database.run(connection -> {
            try (PreparedStatement unlock = connection.prepareStatement(database.dialect().insertCosmeticUnlock(unlocksTable))) {
                unlock.setString(1, uuid.toString());
                unlock.setString(2, item.category().id());
                unlock.setString(3, item.id());
                unlock.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon gratis cosmetic " + item.id() + " niet opslaan", error);
            return null;
        });
    }

    /** Koopt een cosmetic met Coins in één database-transactie. Antwoord komt terug op de main thread. */
    public CompletableFuture<PurchaseResult> purchase(Player player, CosmeticRegistry.Item item) {
        UUID uuid = player.getUniqueId();
        if (owns(uuid, item)) {
            return CompletableFuture.completedFuture(PurchaseResult.ALREADY_OWNED);
        }
        int price = item.price();
        if (coins.balance(uuid) < price) {
            return CompletableFuture.completedFuture(PurchaseResult.TOO_FEW_COINS);
        }
        String coinsTable = database.table(Database.COINS);
        String unlocksTable = database.table(Database.COSMETIC_UNLOCKS);
        CompletableFuture<PurchaseResult> result = new CompletableFuture<>();
        database.supply(connection -> {
            boolean autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                if (price > 0) {
                    try (PreparedStatement pay = connection.prepareStatement(
                            "UPDATE " + coinsTable + " SET coins = coins - ? WHERE uuid = ? AND coins >= ?")) {
                        pay.setInt(1, price);
                        pay.setString(2, uuid.toString());
                        pay.setInt(3, price);
                        if (pay.executeUpdate() == 0) {
                            connection.rollback();
                            return PurchaseResult.TOO_FEW_COINS;
                        }
                    }
                }
                try (PreparedStatement unlock = connection.prepareStatement(database.dialect().insertCosmeticUnlock(unlocksTable))) {
                    unlock.setString(1, uuid.toString());
                    unlock.setString(2, item.category().id());
                    unlock.setString(3, item.id());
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
                logger.log(Level.SEVERE, "Aankoop van cosmetic " + item.id() + " door " + player.getName() + " mislukte", error);
                result.complete(PurchaseResult.FAILED);
                return;
            }
            if (outcome == PurchaseResult.BOUGHT) {
                coins.deductCached(uuid, price);
                cache.compute(uuid, (key, existing) -> {
                    Profile base = existing == null ? Profile.empty() : existing;
                    Map<CosmeticCategory, Set<String>> updated = new EnumMap<>(CosmeticCategory.class);
                    base.unlocked().forEach((cat, set) -> updated.put(cat, new HashSet<>(set)));
                    updated.computeIfAbsent(item.category(), k -> new HashSet<>()).add(item.id());
                    return new Profile(updated, base.equipped());
                });
            }
            result.complete(outcome);
        }));
        return result;
    }

    private CompletableFuture<Profile> fetch(UUID uuid) {
        String unlocksTable = database.table(Database.COSMETIC_UNLOCKS);
        String equippedTable = database.table(Database.COSMETICS);
        return database.supply(connection -> {
            Map<CosmeticCategory, Set<String>> unlocked = new EnumMap<>(CosmeticCategory.class);
            try (PreparedStatement statement = connection.prepareStatement("SELECT category, cosmetic FROM " + unlocksTable + " WHERE uuid = ?")) {
                statement.setString(1, uuid.toString());
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        CosmeticCategory category = CosmeticCategory.byId(rows.getString(1));
                        if (category != null) {
                            unlocked.computeIfAbsent(category, k -> new HashSet<>()).add(rows.getString(2));
                        }
                    }
                }
            }
            Map<CosmeticCategory, String> equipped = new EnumMap<>(CosmeticCategory.class);
            try (PreparedStatement statement = connection.prepareStatement("SELECT category, cosmetic FROM " + equippedTable + " WHERE uuid = ?")) {
                statement.setString(1, uuid.toString());
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        CosmeticCategory category = CosmeticCategory.byId(rows.getString(1));
                        if (category != null) {
                            equipped.put(category, rows.getString(2));
                        }
                    }
                }
            }
            return new Profile(unlocked, equipped);
        });
    }
}
