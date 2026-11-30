package nl.kingdomserver.hungergames.storage;

/**
 * SQL-verschillen tussen SQLite en MySQL.
 */
public enum Dialect {

    SQLITE {
        @Override
        public String addPoints(String table) {
            return "INSERT INTO " + table + " (uuid, points) VALUES (?, ?) ON CONFLICT(uuid) DO UPDATE SET points = points + excluded.points";
        }

        @Override
        public String insertUnlock(String table) {
            return "INSERT OR IGNORE INTO " + table + " (uuid, kit) VALUES (?, ?)";
        }

        @Override
        public String setKitLevel(String table) {
            return "INSERT INTO " + table + " (uuid, kit, level) VALUES (?, ?, ?) ON CONFLICT(uuid, kit) DO UPDATE SET level = excluded.level";
        }

        @Override
        public String upsertQuest(String table) {
            return "INSERT INTO " + table + " (uuid, period, quest, progress, done) VALUES (?, ?, ?, ?, ?) "
                    + "ON CONFLICT(uuid, period, quest) DO UPDATE SET progress = excluded.progress, done = excluded.done";
        }

        @Override
        public String addKingdomStats(String table) {
            return "INSERT INTO " + table + " (kingdom, wins, kills, players) VALUES (?, ?, ?, ?) ON CONFLICT(kingdom) DO UPDATE SET "
                    + "wins = wins + excluded.wins, kills = kills + excluded.kills, players = players + excluded.players";
        }

        @Override
        public String addCoins(String table) {
            return "INSERT INTO " + table + " (uuid, coins) VALUES (?, ?) ON CONFLICT(uuid) DO UPDATE SET coins = coins + excluded.coins";
        }

        @Override
        public String setCoins(String table) {
            return "INSERT INTO " + table + " (uuid, coins) VALUES (?, ?) ON CONFLICT(uuid) DO UPDATE SET coins = excluded.coins";
        }

        @Override
        public String insertCosmeticUnlock(String table) {
            return "INSERT OR IGNORE INTO " + table + " (uuid, category, cosmetic) VALUES (?, ?, ?)";
        }

        @Override
        public String upsertCosmetic(String table) {
            return "INSERT INTO " + table + " (uuid, category, cosmetic) VALUES (?, ?, ?) "
                    + "ON CONFLICT(uuid, category) DO UPDATE SET cosmetic = excluded.cosmetic";
        }

        @Override
        public String upsertDailyStreak(String table) {
            return "INSERT INTO " + table + " (uuid, streak, last_date, reroll_date) VALUES (?, ?, ?, ?) "
                    + "ON CONFLICT(uuid) DO UPDATE SET streak = excluded.streak, last_date = excluded.last_date, reroll_date = excluded.reroll_date";
        }

        @Override
        public String upsertLevel(String table) {
            return "INSERT INTO " + table + " (uuid, xp, level, prestige) VALUES (?, ?, ?, ?) "
                    + "ON CONFLICT(uuid) DO UPDATE SET xp = excluded.xp, level = excluded.level, prestige = excluded.prestige";
        }

        @Override
        public String insertPassClaim(String table) {
            return "INSERT OR IGNORE INTO " + table + " (uuid, season, tier) VALUES (?, ?, ?)";
        }

        @Override
        public String upsertAchievement(String table) {
            return "INSERT INTO " + table + " (uuid, achievement, progress, done) VALUES (?, ?, ?, ?) "
                    + "ON CONFLICT(uuid, achievement) DO UPDATE SET progress = excluded.progress, done = excluded.done";
        }

        @Override
        public String addKingdomMastery(String table) {
            return "INSERT INTO " + table + " (uuid, kingdom, xp, wins, games) VALUES (?, ?, ?, ?, ?) "
                    + "ON CONFLICT(uuid, kingdom) DO UPDATE SET xp = xp + excluded.xp, wins = wins + excluded.wins, games = games + excluded.games";
        }

        @Override
        public String addWeeklyKingdom(String table) {
            return "INSERT INTO " + table + " (week, kingdom, wins, kills, players) VALUES (?, ?, ?, ?, ?) "
                    + "ON CONFLICT(week, kingdom) DO UPDATE SET wins = wins + excluded.wins, kills = kills + excluded.kills, players = players + excluded.players";
        }

        @Override
        public String addCrateKeys(String table) {
            return "INSERT INTO " + table + " (uuid, keys_count) VALUES (?, ?) "
                    + "ON CONFLICT(uuid) DO UPDATE SET keys_count = keys_count + excluded.keys_count";
        }

        @Override
        public String insertQuestBonus(String table) {
            return "INSERT OR IGNORE INTO " + table + " (uuid, period) VALUES (?, ?)";
        }

        @Override
        public String upsertQuestReroll(String table) {
            return "INSERT INTO " + table + " (uuid, period, slot, quest) VALUES (?, ?, ?, ?) "
                    + "ON CONFLICT(uuid, period, slot) DO UPDATE SET quest = excluded.quest";
        }

        @Override
        public String createStats(String table) {
            return "CREATE TABLE IF NOT EXISTS " + table + " ("
                    + "uuid VARCHAR(36) PRIMARY KEY NOT NULL, "
                    + "name VARCHAR(16) NOT NULL, "
                    + "wins INTEGER NOT NULL DEFAULT 0, "
                    + "kills INTEGER NOT NULL DEFAULT 0, "
                    + "deaths INTEGER NOT NULL DEFAULT 0, "
                    + "games_played INTEGER NOT NULL DEFAULT 0, "
                    + "longest_survival INTEGER NOT NULL DEFAULT 0, "
                    + "chests_opened INTEGER NOT NULL DEFAULT 0)";
        }

        @Override
        public String createSnapshots(String table) {
            return "CREATE TABLE IF NOT EXISTS " + table + " ("
                    + "uuid VARCHAR(36) PRIMARY KEY NOT NULL, "
                    + "data BLOB NOT NULL, "
                    + "created_at BIGINT NOT NULL)";
        }

        @Override
        public String upsertStats(String table) {
            return "INSERT INTO " + table + " (uuid, name, wins, kills, deaths, games_played, longest_survival, chests_opened) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT(uuid) DO UPDATE SET "
                    + "name = excluded.name, "
                    + "wins = wins + excluded.wins, "
                    + "kills = kills + excluded.kills, "
                    + "deaths = deaths + excluded.deaths, "
                    + "games_played = games_played + excluded.games_played, "
                    + "longest_survival = MAX(longest_survival, excluded.longest_survival), "
                    + "chests_opened = chests_opened + excluded.chests_opened";
        }
    },

    MYSQL {
        @Override
        public String addPoints(String table) {
            return "INSERT INTO " + table + " (uuid, points) VALUES (?, ?) ON DUPLICATE KEY UPDATE points = points + VALUES(points)";
        }

        @Override
        public String insertUnlock(String table) {
            return "INSERT IGNORE INTO " + table + " (uuid, kit) VALUES (?, ?)";
        }

        @Override
        public String setKitLevel(String table) {
            return "INSERT INTO " + table + " (uuid, kit, level) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE level = VALUES(level)";
        }

        @Override
        public String upsertQuest(String table) {
            return "INSERT INTO " + table + " (uuid, period, quest, progress, done) VALUES (?, ?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE progress = VALUES(progress), done = VALUES(done)";
        }

        @Override
        public String addKingdomStats(String table) {
            return "INSERT INTO " + table + " (kingdom, wins, kills, players) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE "
                    + "wins = wins + VALUES(wins), kills = kills + VALUES(kills), players = players + VALUES(players)";
        }

        @Override
        public String addCoins(String table) {
            return "INSERT INTO " + table + " (uuid, coins) VALUES (?, ?) ON DUPLICATE KEY UPDATE coins = coins + VALUES(coins)";
        }

        @Override
        public String setCoins(String table) {
            return "INSERT INTO " + table + " (uuid, coins) VALUES (?, ?) ON DUPLICATE KEY UPDATE coins = VALUES(coins)";
        }

        @Override
        public String insertCosmeticUnlock(String table) {
            return "INSERT IGNORE INTO " + table + " (uuid, category, cosmetic) VALUES (?, ?, ?)";
        }

        @Override
        public String upsertCosmetic(String table) {
            return "INSERT INTO " + table + " (uuid, category, cosmetic) VALUES (?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE cosmetic = VALUES(cosmetic)";
        }

        @Override
        public String upsertDailyStreak(String table) {
            return "INSERT INTO " + table + " (uuid, streak, last_date, reroll_date) VALUES (?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE streak = VALUES(streak), last_date = VALUES(last_date), reroll_date = VALUES(reroll_date)";
        }

        @Override
        public String upsertLevel(String table) {
            return "INSERT INTO " + table + " (uuid, xp, level, prestige) VALUES (?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE xp = VALUES(xp), level = VALUES(level), prestige = VALUES(prestige)";
        }

        @Override
        public String insertPassClaim(String table) {
            return "INSERT IGNORE INTO " + table + " (uuid, season, tier) VALUES (?, ?, ?)";
        }

        @Override
        public String upsertAchievement(String table) {
            return "INSERT INTO " + table + " (uuid, achievement, progress, done) VALUES (?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE progress = VALUES(progress), done = VALUES(done)";
        }

        @Override
        public String addKingdomMastery(String table) {
            return "INSERT INTO " + table + " (uuid, kingdom, xp, wins, games) VALUES (?, ?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE xp = xp + VALUES(xp), wins = wins + VALUES(wins), games = games + VALUES(games)";
        }

        @Override
        public String addWeeklyKingdom(String table) {
            return "INSERT INTO " + table + " (week, kingdom, wins, kills, players) VALUES (?, ?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE wins = wins + VALUES(wins), kills = kills + VALUES(kills), players = players + VALUES(players)";
        }

        @Override
        public String addCrateKeys(String table) {
            return "INSERT INTO " + table + " (uuid, keys_count) VALUES (?, ?) "
                    + "ON DUPLICATE KEY UPDATE keys_count = keys_count + VALUES(keys_count)";
        }

        @Override
        public String insertQuestBonus(String table) {
            return "INSERT IGNORE INTO " + table + " (uuid, period) VALUES (?, ?)";
        }

        @Override
        public String upsertQuestReroll(String table) {
            return "INSERT INTO " + table + " (uuid, period, slot, quest) VALUES (?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE quest = VALUES(quest)";
        }

        @Override
        public String createStats(String table) {
            return "CREATE TABLE IF NOT EXISTS " + table + " ("
                    + "uuid VARCHAR(36) NOT NULL PRIMARY KEY, "
                    + "name VARCHAR(16) NOT NULL, "
                    + "wins INT NOT NULL DEFAULT 0, "
                    + "kills INT NOT NULL DEFAULT 0, "
                    + "deaths INT NOT NULL DEFAULT 0, "
                    + "games_played INT NOT NULL DEFAULT 0, "
                    + "longest_survival INT NOT NULL DEFAULT 0, "
                    + "chests_opened INT NOT NULL DEFAULT 0"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";
        }

        @Override
        public String createSnapshots(String table) {
            return "CREATE TABLE IF NOT EXISTS " + table + " ("
                    + "uuid VARCHAR(36) NOT NULL PRIMARY KEY, "
                    + "data LONGBLOB NOT NULL, "
                    + "created_at BIGINT NOT NULL"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";
        }

        @Override
        public String upsertStats(String table) {
            return "INSERT INTO " + table + " (uuid, name, wins, kills, deaths, games_played, longest_survival, chests_opened) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE "
                    + "name = VALUES(name), "
                    + "wins = wins + VALUES(wins), "
                    + "kills = kills + VALUES(kills), "
                    + "deaths = deaths + VALUES(deaths), "
                    + "games_played = games_played + VALUES(games_played), "
                    + "longest_survival = GREATEST(longest_survival, VALUES(longest_survival)), "
                    + "chests_opened = chests_opened + VALUES(chests_opened)";
        }
    };

    public abstract String createStats(String table);

    public String createPoints(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL PRIMARY KEY, points INTEGER NOT NULL DEFAULT 0)";
    }

    public String createUnlocks(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL, kit VARCHAR(32) NOT NULL, PRIMARY KEY (uuid, kit))";
    }

    public String createKitLevels(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL, kit VARCHAR(32) NOT NULL, "
                + "level INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (uuid, kit))";
    }

    public String createQuests(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL, period VARCHAR(16) NOT NULL, "
                + "quest VARCHAR(32) NOT NULL, progress INTEGER NOT NULL DEFAULT 0, done INTEGER NOT NULL DEFAULT 0, "
                + "PRIMARY KEY (uuid, period, quest))";
    }

    public String createKingdomStats(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (kingdom VARCHAR(32) NOT NULL PRIMARY KEY, "
                + "wins INTEGER NOT NULL DEFAULT 0, kills INTEGER NOT NULL DEFAULT 0, players INTEGER NOT NULL DEFAULT 0)";
    }

    public String createCoins(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL PRIMARY KEY, coins INTEGER NOT NULL DEFAULT 0)";
    }

    public String createCosmetics(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL, category VARCHAR(24) NOT NULL, "
                + "cosmetic VARCHAR(32) NOT NULL, PRIMARY KEY (uuid, category))";
    }

    public String createCosmeticUnlocks(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL, category VARCHAR(24) NOT NULL, "
                + "cosmetic VARCHAR(32) NOT NULL, PRIMARY KEY (uuid, category, cosmetic))";
    }

    public String createDailyStreaks(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL PRIMARY KEY, "
                + "streak INTEGER NOT NULL DEFAULT 0, last_date VARCHAR(16) NOT NULL DEFAULT '', reroll_date VARCHAR(16) NOT NULL DEFAULT '')";
    }

    public String createLevels(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL PRIMARY KEY, "
                + "xp INTEGER NOT NULL DEFAULT 0, level INTEGER NOT NULL DEFAULT 1, prestige INTEGER NOT NULL DEFAULT 0)";
    }

    public String createPassClaims(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL, season VARCHAR(16) NOT NULL, "
                + "tier INTEGER NOT NULL, PRIMARY KEY (uuid, season, tier))";
    }

    public String createAchievements(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL, achievement VARCHAR(32) NOT NULL, "
                + "progress INTEGER NOT NULL DEFAULT 0, done INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (uuid, achievement))";
    }

    public String createKingdomMastery(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL, kingdom VARCHAR(32) NOT NULL, "
                + "xp INTEGER NOT NULL DEFAULT 0, wins INTEGER NOT NULL DEFAULT 0, games INTEGER NOT NULL DEFAULT 0, "
                + "PRIMARY KEY (uuid, kingdom))";
    }

    public String createWeeklyKingdoms(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (week VARCHAR(16) NOT NULL, kingdom VARCHAR(32) NOT NULL, "
                + "wins INTEGER NOT NULL DEFAULT 0, kills INTEGER NOT NULL DEFAULT 0, players INTEGER NOT NULL DEFAULT 0, "
                + "PRIMARY KEY (week, kingdom))";
    }

    public String createCrateKeys(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL PRIMARY KEY, keys_count INTEGER NOT NULL DEFAULT 0)";
    }

    public String createQuestBonuses(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL, period VARCHAR(16) NOT NULL, PRIMARY KEY (uuid, period))";
    }

    public String createQuestRerolls(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) NOT NULL, period VARCHAR(16) NOT NULL, "
                + "slot INTEGER NOT NULL, quest VARCHAR(32) NOT NULL, PRIMARY KEY (uuid, period, slot))";
    }

    public abstract String upsertDailyStreak(String table);

    public abstract String upsertLevel(String table);

    public abstract String insertPassClaim(String table);

    public abstract String upsertAchievement(String table);

    public abstract String addKingdomMastery(String table);

    public abstract String addWeeklyKingdom(String table);

    public abstract String addCrateKeys(String table);

    public abstract String insertQuestBonus(String table);

    public abstract String upsertQuestReroll(String table);

    /** Telt coins op bij het saldo. */
    public abstract String addCoins(String table);

    /** Stelt het coins-saldo exact in. */
    public abstract String setCoins(String table);

    /** Legt een cosmetische ontgrendeling vast. */
    public abstract String insertCosmeticUnlock(String table);

    /** Slaat de geselecteerde cosmetic voor een categorie op. */
    public abstract String upsertCosmetic(String table);

    /** Zet het upgrade-niveau van een klasse. */
    public abstract String setKitLevel(String table);

    /** Slaat de voortgang van één opdracht op. */
    public abstract String upsertQuest(String table);

    /** Telt overwinningen, kills en spelers op bij een rijk. */
    public abstract String addKingdomStats(String table);

    /** Telt punten op bij het saldo (en maakt de rij aan als die nog niet bestaat). */
    public abstract String addPoints(String table);

    /** Legt een ontgrendeling vast; een dubbele wordt genegeerd. */
    public abstract String insertUnlock(String table);

    public abstract String createSnapshots(String table);

    /** Upsert die de meegegeven waarden optelt bij de bestaande (deltas). */
    public abstract String upsertStats(String table);

    public String replaceSnapshot(String table) {
        return "REPLACE INTO " + table + " (uuid, data, created_at) VALUES (?, ?, ?)";
    }
}
