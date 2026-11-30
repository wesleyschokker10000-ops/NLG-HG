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
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Toernooi XP, Levels (1 t/m 100), Level Milestones en Prestige-sterren.
 */
public final class LevelService {

    public record LevelData(int xp, int level, int prestige) {
        public static LevelData initial() {
            return new LevelData(0, 1, 0);
        }
    }

    private final Database database;
    private final ConfigService config;
    private final CoinService coins;
    private final PointsService points;
    private final BoosterService boosters;
    private final Herald herald;
    private final SoundPalette sounds;
    private final Logger logger;
    private final ConcurrentHashMap<UUID, LevelData> cache = new ConcurrentHashMap<>();
    private volatile BiConsumer<Player, Integer> keyGiver = (player, amount) -> {};

    public LevelService(Database database, ConfigService config, CoinService coins, PointsService points,
                        BoosterService boosters, Herald herald, SoundPalette sounds, Logger logger) {
        this.database = database;
        this.config = config;
        this.coins = coins;
        this.points = points;
        this.boosters = boosters;
        this.herald = herald;
        this.sounds = sounds;
        this.logger = logger;
    }

    public void keyGiver(BiConsumer<Player, Integer> keyGiver) {
        this.keyGiver = keyGiver != null ? keyGiver : (p, a) -> {};
    }

    public void load(UUID uuid) {
        String table = database.table(Database.LEVELS);
        database.supply(connection -> {
            try (PreparedStatement st = connection.prepareStatement("SELECT xp, level, prestige FROM " + table + " WHERE uuid = ?")) {
                st.setString(1, uuid.toString());
                try (ResultSet rs = st.executeQuery()) {
                    if (rs.next()) {
                        return new LevelData(Math.max(0, rs.getInt(1)), Math.max(1, rs.getInt(2)), Math.max(0, rs.getInt(3)));
                    }
                    return LevelData.initial();
                }
            }
        }).thenAccept(data -> cache.put(uuid, data)).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon level van " + uuid + " niet laden", error);
            return null;
        });
    }

    public void unload(UUID uuid) {
        cache.remove(uuid);
    }

    public LevelData data(UUID uuid) {
        return cache.getOrDefault(uuid, LevelData.initial());
    }

    public int xpNeededFor(int level) {
        PluginConfig.LevelConfig cfg = config.config().progression().levels();
        return xpNeededFor(level, cfg.baseXp(), cfg.xpPerLevel());
    }

    public static int xpNeededFor(int level, int baseXp, int xpPerLevel) {
        return Math.max(10, baseXp + Math.max(0, level - 1) * xpPerLevel);
    }

    /** Totale cumulatieve XP (gebruikt voor de Kroonpas). */
    public int totalXp(UUID uuid) {
        LevelData d = data(uuid);
        PluginConfig.LevelConfig cfg = config.config().progression().levels();
        int sum = d.xp();
        for (int l = 1; l < d.level(); l++) {
            sum += xpNeededFor(l, cfg.baseXp(), cfg.xpPerLevel());
        }
        return sum + d.prestige() * 10_000;
    }

    /** Permanente Coin-factor op basis van Prestige-sterren (bijv. 1.10 bij Prestige 2). */
    public double prestigeCoinFactor(UUID uuid) {
        PluginConfig.LevelConfig cfg = config.config().progression().levels();
        int prestige = data(uuid).prestige();
        return 1.0 + (prestige * cfg.prestigeCoinBonusPercent()) / 100.0;
    }

    public String prestigeBadge(int prestige) {
        if (prestige <= 0) {
            return "";
        }
        if (prestige >= 5) {
            return "✦".repeat(prestige - 4) + "★".repeat(4);
        }
        return "★".repeat(prestige);
    }

    /** Geeft XP (met Booster / Dubbel Weekend multiplier) en verwerkt level-ups + milestones. */
    public void addXp(Player player, int baseXp) {
        PluginConfig.LevelConfig cfg = config.config().progression().levels();
        if (!cfg.enabled() || baseXp <= 0) {
            return;
        }
        int gained = (int) Math.round(baseXp * boosters.xpMultiplier(player.getUniqueId()));
        UUID uuid = player.getUniqueId();
        LevelData old = data(uuid);
        int xp = old.xp() + gained;
        int level = old.level();
        int prestige = old.prestige();
        int levelsGained = 0;

        while (level < cfg.maxLevel()) {
            int needed = xpNeededFor(level, cfg.baseXp(), cfg.xpPerLevel());
            if (xp < needed) {
                break;
            }
            xp -= needed;
            level++;
            levelsGained++;
            if (level % 5 == 0) {
                if (cfg.milestoneCoins() > 0) {
                    coins.add(player, cfg.milestoneCoins());
                }
                if (cfg.milestonePoints() > 0) {
                    points.add(player, cfg.milestonePoints());
                }
                herald.send(player, "level.milestone",
                        Placeholder.unparsed("level", String.valueOf(level)),
                        Placeholder.unparsed("coins", String.valueOf(cfg.milestoneCoins())),
                        Placeholder.unparsed("points", String.valueOf(cfg.milestonePoints())));
                if (level % 10 == 0) {
                    keyGiver.accept(player, 1);
                }
            }
        }
        LevelData updated = new LevelData(xp, level, prestige);
        cache.put(uuid, updated);
        save(uuid, updated);
        if (levelsGained > 0) {
            herald.send(player, "level.level-up", Placeholder.unparsed("level", String.valueOf(level)));
            sounds.play(player, SoundPalette.Cue.CROWN);
        }
    }

    /** Voert Prestige uit als de speler op max-level staat. */
    public void prestige(Player player) {
        PluginConfig.LevelConfig cfg = config.config().progression().levels();
        UUID uuid = player.getUniqueId();
        LevelData current = data(uuid);
        if (current.prestige() >= cfg.maxPrestige()) {
            herald.send(player, "level.prestige-max");
            return;
        }
        if (current.level() < cfg.maxLevel()) {
            herald.send(player, "level.prestige-not-ready",
                    Placeholder.unparsed("max", String.valueOf(cfg.maxLevel())),
                    Placeholder.unparsed("level", String.valueOf(current.level())));
            return;
        }
        int nextPrestige = current.prestige() + 1;
        LevelData updated = new LevelData(0, 1, nextPrestige);
        cache.put(uuid, updated);
        save(uuid, updated);
        int bonusPercent = nextPrestige * cfg.prestigeCoinBonusPercent();
        herald.send(player, "level.prestige-success",
                Placeholder.unparsed("prestige", prestigeBadge(nextPrestige)),
                Placeholder.unparsed("bonus", String.valueOf(bonusPercent)));
        sounds.play(player, SoundPalette.Cue.CROWN);
        keyGiver.accept(player, 2);
    }

    /** Toont het level-, XP- en Prestige-overzicht aan een speler. */
    public void showInfo(Player player) {
        PluginConfig.LevelConfig cfg = config.config().progression().levels();
        UUID uuid = player.getUniqueId();
        LevelData d = data(uuid);
        int needed = xpNeededFor(d.level(), cfg.baseXp(), cfg.xpPerLevel());
        int barLen = 15;
        int filled = (int) Math.floor(barLen * Math.min(1.0, d.xp() / (double) needed));
        int bonus = d.prestige() * cfg.prestigeCoinBonusPercent();
        double coinMult = boosters.coinMultiplier(uuid, prestigeCoinFactor(uuid));
        double xpMult = boosters.xpMultiplier(uuid);
        herald.sendList(player, "level.info",
                Placeholder.unparsed("level", String.valueOf(d.level())),
                Placeholder.unparsed("max", String.valueOf(cfg.maxLevel())),
                Placeholder.unparsed("prestige", prestigeBadge(d.prestige())),
                Placeholder.unparsed("xp", String.valueOf(d.xp())),
                Placeholder.unparsed("needed", String.valueOf(needed)),
                Placeholder.unparsed("bar", "|".repeat(filled)),
                Placeholder.unparsed("rest", "|".repeat(barLen - filled)),
                Placeholder.unparsed("bonus", String.valueOf(bonus)),
                Placeholder.unparsed("mult", BoosterService.formatMult(coinMult)),
                Placeholder.unparsed("xpmult", BoosterService.formatMult(xpMult)));
        if (boosters.isDoubleWeekend()) {
            herald.send(player, "level.double-weekend-active");
        }
    }

    private void save(UUID uuid, LevelData data) {
        String table = database.table(Database.LEVELS);
        database.run(connection -> {
            try (PreparedStatement st = connection.prepareStatement(database.dialect().upsertLevel(table))) {
                st.setString(1, uuid.toString());
                st.setInt(2, data.xp());
                st.setInt(3, data.level());
                st.setInt(4, data.prestige());
                st.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon level van " + uuid + " niet opslaan", error);
            return null;
        });
    }
}
