package nl.kingdomserver.hungergames.progression;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.storage.Database;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * De gratis Seizoens-Kroonpas (30 tiers per maand): spelers ontgrendelen tiers door Toernooi XP te verdienen
 * en claimen Coins, Strijdpunten, 2x Boosters en Mystery Crate Sleutels in /pas.
 */
public final class BattlePassService {

    public record TierReward(int tier, String description, Material icon, int coins, int points, int keys, int boosterMinutes) {
    }

    private final Database database;
    private final ConfigService config;
    private final LevelService levels;
    private final CoinService coins;
    private final PointsService points;
    private final BoosterService boosters;
    private final Herald herald;
    private final SoundPalette sounds;
    private final Logger logger;
    private final ConcurrentHashMap<UUID, Set<Integer>> claimed = new ConcurrentHashMap<>();
    private volatile BiConsumer<Player, Integer> keyGiver = (p, a) -> {};

    public BattlePassService(Database database, ConfigService config, LevelService levels, CoinService coins,
                             PointsService points, BoosterService boosters, Herald herald, SoundPalette sounds, Logger logger) {
        this.database = database;
        this.config = config;
        this.levels = levels;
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

    public boolean enabled() {
        return config.config().progression().battlePass().enabled();
    }

    public String currentSeason() {
        return YearMonth.now().toString();
    }

    public int maxTiers() {
        return config.config().progression().battlePass().tiers();
    }

    public int xpForTier(int tier) {
        return tier * config.config().progression().battlePass().xpPerTier();
    }

    /** Hoogste vrijgespeelde tier voor deze speler. */
    public int unlockedTier(UUID uuid) {
        PluginConfig.BattlePassConfig bp = config.config().progression().battlePass();
        int xp = levels.totalXp(uuid);
        return Math.min(bp.tiers(), xp / Math.max(1, bp.xpPerTier()));
    }

    public boolean isClaimed(UUID uuid, int tier) {
        Set<Integer> set = claimed.get(uuid);
        return set != null && set.contains(tier);
    }

    public TierReward rewardFor(int tier) {
        if (tier % 10 == 0) {
            int coinBonus = 200 + tier * 10;
            return new TierReward(tier, coinBonus + " Coins + 1 Sleutel + 30m Booster", Material.NETHER_STAR, coinBonus, 100, 1, 30);
        }
        if (tier % 5 == 0) {
            return new TierReward(tier, "150 Coins + 1 Schatkist-sleutel", Material.TRIPWIRE_HOOK, 150, 50, 1, 0);
        }
        if (tier % 3 == 0) {
            return new TierReward(tier, "2x Coins Booster (15 min) + 75 Coins", Material.BLAZE_POWDER, 75, 25, 0, 15);
        }
        if (tier % 2 == 0) {
            int pts = 40 + tier * 2;
            return new TierReward(tier, pts + " Strijdpunten + 50 Coins", Material.EXPERIENCE_BOTTLE, 50, pts, 0, 0);
        }
        int c = 60 + tier * 5;
        return new TierReward(tier, c + " Coins", Material.GOLD_INGOT, c, 0, 0, 0);
    }

    public void load(UUID uuid) {
        String season = currentSeason();
        String table = database.table(Database.PASS_CLAIMS);
        database.supply(connection -> {
            Set<Integer> set = ConcurrentHashMap.newKeySet();
            try (PreparedStatement st = connection.prepareStatement("SELECT tier FROM " + table + " WHERE uuid = ? AND season = ?")) {
                st.setString(1, uuid.toString());
                st.setString(2, season);
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) {
                        set.add(rs.getInt(1));
                    }
                }
            }
            return set;
        }).thenAccept(set -> claimed.put(uuid, set)).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon Kroonpas-claims van " + uuid + " niet laden", error);
            return null;
        });
    }

    public void unload(UUID uuid) {
        claimed.remove(uuid);
    }

    public boolean claim(Player player, int tier) {
        if (!enabled() || tier < 1 || tier > maxTiers()) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        if (unlockedTier(uuid) < tier || isClaimed(uuid, tier)) {
            sounds.play(player, SoundPalette.Cue.DENIED);
            return false;
        }
        claimed.computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet()).add(tier);
        String season = currentSeason();
        String table = database.table(Database.PASS_CLAIMS);
        database.run(connection -> {
            try (PreparedStatement st = connection.prepareStatement(database.dialect().insertPassClaim(table))) {
                st.setString(1, uuid.toString());
                st.setString(2, season);
                st.setInt(3, tier);
                st.executeUpdate();
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon Kroonpas-claim van " + player.getName() + " niet opslaan", error);
            return null;
        });

        TierReward reward = rewardFor(tier);
        if (reward.coins() > 0) {
            coins.add(player, reward.coins());
        }
        if (reward.points() > 0) {
            points.add(player, reward.points());
        }
        if (reward.keys() > 0) {
            keyGiver.accept(player, reward.keys());
        }
        if (reward.boosterMinutes() > 0) {
            boosters.activate(player, reward.boosterMinutes(), 2.0);
        }
        herald.send(player, "pass.claimed",
                Placeholder.unparsed("tier", String.valueOf(tier)),
                Placeholder.unparsed("reward", reward.description()));
        sounds.play(player, SoundPalette.Cue.CROWN);
        return true;
    }

    public LevelService levels() {
        return levels;
    }
}
