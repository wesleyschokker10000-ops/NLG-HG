package nl.kingdomserver.hungergames.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import nl.kingdomserver.hungergames.config.PluginConfig;

import java.io.File;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Databaseverbinding (HikariCP) met een eigen threadpool. Niets hierin draait op de main thread.
 */
public final class Database implements AutoCloseable {

    @FunctionalInterface
    public interface SqlFunction<T> {
        T apply(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlConsumer {
        void accept(Connection connection) throws SQLException;
    }

    public static final String STATS = "stats";
    public static final String SNAPSHOTS = "snapshots";
    public static final String POINTS = "points";
    public static final String UNLOCKS = "unlocks";
    public static final String KIT_LEVELS = "kit_levels";
    public static final String QUESTS = "quests";
    public static final String KINGDOM_STATS = "kingdom_stats";
    public static final String COINS = "coins";
    public static final String COSMETICS = "cosmetics";
    public static final String COSMETIC_UNLOCKS = "cosmetic_unlocks";
    public static final String DAILY_STREAKS = "daily_streaks";
    public static final String LEVELS = "levels";
    public static final String PASS_CLAIMS = "pass_claims";
    public static final String ACHIEVEMENTS = "achievements";
    public static final String KINGDOM_MASTERY = "kingdom_mastery";
    public static final String WEEKLY_KINGDOMS = "weekly_kingdoms";
    public static final String CRATE_KEYS = "crate_keys";
    public static final String QUEST_BONUSES = "quest_bonuses";
    public static final String QUEST_REROLLS = "quest_rerolls";

    private final HikariDataSource source;
    private final ExecutorService executor;
    private final Dialect dialect;
    private final String prefix;
    private final Logger logger;
    private final CompletableFuture<Void> ready = new CompletableFuture<>();

    private Database(HikariDataSource source, ExecutorService executor, Dialect dialect, String prefix, Logger logger) {
        this.source = source;
        this.executor = executor;
        this.dialect = dialect;
        this.prefix = prefix;
        this.logger = logger;
    }

    public static Database create(PluginConfig.Storage storage, File dataFolder, Logger logger) {
        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("KingdomToernooi");
        hikari.setInitializationFailTimeout(-1);
        Dialect dialect;
        int threads;
        if (storage.type() == PluginConfig.StorageType.MYSQL) {
            dialect = Dialect.MYSQL;
            hikari.setDriverClassName("com.mysql.cj.jdbc.Driver");
            hikari.setJdbcUrl("jdbc:mysql://" + storage.host() + ":" + storage.port() + "/" + storage.database()
                    + "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8&useUnicode=true");
            hikari.setUsername(storage.username());
            hikari.setPassword(storage.password());
            hikari.setMaximumPoolSize(storage.poolSize());
            hikari.setMinimumIdle(1);
            hikari.addDataSourceProperty("cachePrepStmts", "true");
            hikari.addDataSourceProperty("prepStmtCacheSize", "64");
            threads = storage.poolSize();
        } else {
            dialect = Dialect.SQLITE;
            File file = new File(dataFolder, storage.sqliteFile());
            hikari.setDriverClassName("org.sqlite.JDBC");
            hikari.setJdbcUrl("jdbc:sqlite:" + file.getAbsolutePath());
            hikari.setMaximumPoolSize(1);
            hikari.addDataSourceProperty("journal_mode", "WAL");
            hikari.addDataSourceProperty("busy_timeout", "5000");
            threads = 1;
        }
        AtomicInteger counter = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, "KingdomToernooi-DB-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        return new Database(new HikariDataSource(hikari), executor, dialect, storage.tablePrefix(), logger);
    }

    /** Maakt tabellen aan. Alle latere queries wachten tot dit klaar is. */
    public CompletableFuture<Void> migrate() {
        CompletableFuture.runAsync(() -> {
            try (Connection connection = source.getConnection(); Statement statement = connection.createStatement()) {
                statement.execute(dialect.createStats(table(STATS)));
                statement.execute(dialect.createSnapshots(table(SNAPSHOTS)));
                statement.execute(dialect.createPoints(table(POINTS)));
                statement.execute(dialect.createUnlocks(table(UNLOCKS)));
                statement.execute(dialect.createKitLevels(table(KIT_LEVELS)));
                statement.execute(dialect.createQuests(table(QUESTS)));
                statement.execute(dialect.createKingdomStats(table(KINGDOM_STATS)));
                statement.execute(dialect.createCoins(table(COINS)));
                statement.execute(dialect.createCosmetics(table(COSMETICS)));
                statement.execute(dialect.createCosmeticUnlocks(table(COSMETIC_UNLOCKS)));
                statement.execute(dialect.createDailyStreaks(table(DAILY_STREAKS)));
                statement.execute(dialect.createLevels(table(LEVELS)));
                statement.execute(dialect.createPassClaims(table(PASS_CLAIMS)));
                statement.execute(dialect.createAchievements(table(ACHIEVEMENTS)));
                statement.execute(dialect.createKingdomMastery(table(KINGDOM_MASTERY)));
                statement.execute(dialect.createWeeklyKingdoms(table(WEEKLY_KINGDOMS)));
                statement.execute(dialect.createCrateKeys(table(CRATE_KEYS)));
                statement.execute(dialect.createQuestBonuses(table(QUEST_BONUSES)));
                statement.execute(dialect.createQuestRerolls(table(QUEST_REROLLS)));
                ready.complete(null);
            } catch (SQLException | RuntimeException ex) {
                logger.log(Level.SEVERE, "Kon de database niet voorbereiden. Statistieken en herstel na een crash werken niet.", ex);
                ready.completeExceptionally(ex);
            }
        }, executor);
        return ready;
    }

    public String table(String name) {
        return prefix + name;
    }

    public Dialect dialect() {
        return dialect;
    }

    public <T> CompletableFuture<T> supply(SqlFunction<T> function) {
        return CompletableFuture.supplyAsync(() -> {
            ready.join();
            try (Connection connection = source.getConnection()) {
                return function.apply(connection);
            } catch (SQLException ex) {
                throw new CompletionException(ex);
            }
        }, executor);
    }

    public CompletableFuture<Void> run(SqlConsumer consumer) {
        return supply(connection -> {
            consumer.accept(connection);
            return null;
        });
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                logger.warning("Database-taken duurden te lang; ze worden afgebroken.");
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
        source.close();
    }
}
