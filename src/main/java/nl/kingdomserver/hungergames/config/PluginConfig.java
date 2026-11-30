package nl.kingdomserver.hungergames.config;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Onveranderlijke momentopname van config.yml. Een lopend toernooi houdt de versie vast
 * waarmee het begon, zodat /toernooi reload geen lopende games beïnvloedt.
 */
public final class PluginConfig {

    public enum StorageType { SQLITE, MYSQL }

    public enum EarlyLeave { NOTHING, TELEPORT_BACK, EXPLODE }

    public enum SpectatorMode { FLY, SPECTATOR }

    public enum TabStyle { GRAY, HIDDEN }

    public enum ReturnTarget { LOBBY, PREVIOUS }

    public enum KingdomMode { SOLO, RIJKENSTRIJD }

    public record Storage(StorageType type, String sqliteFile, String tablePrefix, String host, int port,
                          String database, String username, String password, int poolSize) {
    }

    public record Timers(int lobbyCountdown, int fullCountdown, int pregame, int grace, int ending,
                         List<Integer> refills, int maxGameTime) {
    }

    public record BorderPhase(int at, double sizeFactor, int duration) {
    }

    public record Border(boolean enabled, double damagePerBlock, double damageBuffer, int warningDistance,
                         List<BorderPhase> phases) {
    }

    public record Feast(boolean enabled, int at, int announceBefore, int chests, int radius, String tier) {
    }

    public record Deathmatch(int players, int countdown, int borderSize, int maxDuration, int finalSize,
                             int shrinkTime, double overtimeDamage) {
    }

    public record Spectator(SpectatorMode mode, TabStyle tab) {
    }

    public record Chests(int scanRadius, int schatkamerRadius) {
    }

    public record Protection(Set<Material> breakable, Set<Material> placeable, boolean tntAutoIgnite,
                             int tntFuseTicks, boolean fireSpread) {
    }

    public record Crown(boolean enabled, boolean keepItem, int fireworkSeconds) {
    }

    public record Broadcasts(boolean winServerWide, boolean startServerWide) {
    }

    public record RewardSet(double money, int points, int coins, List<String> commands) {
    }

    public record Rewards(RewardSet win, RewardSet kill, RewardSet participation) {
    }

    public record KingdomDefinition(String id, String name, String prefix, String color, String icon, String trim, List<String> lore) {
    }

    public record Kingdoms(boolean enabled, KingdomMode mode, boolean fairBalance, int maxDifference, List<KingdomDefinition> list) {
        public boolean rijkenstrijd() {
            return enabled && mode == KingdomMode.RIJKENSTRIJD && list.size() >= 2;
        }
    }

    public record RankDefinition(int wins, String title) {
    }

    public record Ui(String serverIp, boolean scoreboard, boolean bossbar, boolean tablist) {
    }

    /** Automatisch meedoen en stemmen op een kaart vanuit de lobby. */
    public record MapVote(boolean enabled, int seconds, int minPlayers, int slot) {
    }

    /** Een drankeffect in de config: type (bijv. speed), duur in seconden en sterkte (0 = I). */
    public record EffectSpec(String type, int seconds, int amplifier) {
    }

    /** Speciale items en de gelukskisten. */
    public record Specials(boolean enabled, double cannonDamage, int bootCharges, int hookUses, double smokeRadius,
                           int smokeSeconds, int hornSeconds, int luckyBlocks, Map<String, Integer> luckyOutcomes) {
    }

    /**
     * Eén upgrade-niveau van een klasse. De bonussen tellen op met de niveaus eronder.
     *
     * @param effectSeconds extra seconden op start-effecten, kill-effecten en de vaardigheid
     * @param abilityUses   extra keren dat de vaardigheid gebruikt kan worden
     */
    public record KitUpgrade(int price, List<String> lore, List<String> items, int effectSeconds, int abilityUses) {
    }

    /** Een klasse: prijs in Strijdpunten (0 = gratis), startitems, effecten en eventueel een vaardigheid. */
    public record KitDefinition(String id, String name, String icon, int price, List<String> lore, List<String> items,
                                List<EffectSpec> startEffects, List<EffectSpec> killEffects, EffectSpec ability,
                                int abilityUses, boolean tracker, boolean randomPotion, List<KitUpgrade> upgrades) {
    }

    /** Bevoorradingskisten die tijdens de strijd uit de lucht vallen. */
    public record Airdrops(boolean enabled, List<Integer> times, String tier, int fallHeight) {
    }

    /** Groepjes vrienden die samen een toernooi in gaan. */
    public record Parties(boolean enabled, int maxSize, int inviteSeconds, boolean allies) {
    }

    /** Meldingen en bonuspunten voor wie veel kills maakt in één toernooi. */
    public record KillStreaks(boolean enabled, List<Integer> announceAt, int serverWideFrom, int bonusFrom,
                              int bonusPoints, int shutdownFrom, int shutdownPoints) {
    }

    /** Wie zich verstopt als er nog maar een paar spelers over zijn, gaat oplichten. */
    public record AntiStalling(boolean enabled, int maxPlayers, int seconds, int radius) {
    }

    public record Holograms(int refreshSeconds, int size) {
    }

    public enum QuestType {
        KILLS, BOW_KILLS, FIRST_BLOOD, CLUTCH_KILL, SHUTDOWN,
        DAMAGE_DEALT, SURVIVE_MINUTES, TOP_3, WINS, GAMES,
        CHESTS, FEAST_CHESTS, AIRDROPS, LUCKY_BLOCKS, DEATHMATCH,
        KILL_STREAK, KINGDOM_WIN, GAMESTYLE_PLAY, GAMESTYLE_WIN,
        SPECIAL_USED, PARTY_PLAY, PARTY_WIN
    }

    /** Een opdracht. {@code kingdom} wordt alleen gebruikt bij KINGDOM_WIN (leeg = elk kingdom). */
    public record QuestDefinition(String id, QuestType type, int goal, int points, int coins, int xp, String name, String kingdom) {
    }

    public record QuestBonus(int coins, int points, int xp, int keys) {
    }

    public record DailyStreakDay(int day, int coins, int points, int xp, int keys, int boosterMinutes) {
    }

    public record DailyStreakConfig(boolean enabled, List<DailyStreakDay> days) {
    }

    public record Quests(boolean enabled, int dailyCount, int weeklyCount, int rerollCost,
                         QuestBonus dailyBonus, QuestBonus weeklyBonus,
                         List<QuestDefinition> daily, List<QuestDefinition> weekly,
                         DailyStreakConfig dailyStreak) {
    }

    public record LevelConfig(boolean enabled, int maxLevel, int maxPrestige, int baseXp, int xpPerLevel,
                              int prestigeCoinBonusPercent, int xpGame, int xpKill, int xpWin, int xpTop3,
                              int xpChest, int xpFirstBlood, int milestoneCoins, int milestonePoints) {
    }

    public record BattlePassConfig(boolean enabled, int tiers, int xpPerTier) {
    }

    public record DoubleWeekendConfig(boolean enabled, java.time.DayOfWeek startDay, java.time.LocalTime startTime,
                                      java.time.DayOfWeek endDay, java.time.LocalTime endTime, java.time.ZoneId timezone,
                                      double coinMultiplier, double xpMultiplier) {
    }

    public record BountyConfig(boolean enabled, int streakStart, int baseCoins, int perKillCoins, int maxCoins, int minManualCoins) {
    }

    public record MasteryTier(String name, int xp, int coins) {
    }

    public record KingdomMasteryConfig(boolean enabled, int xpGame, int xpKill, int xpWin, List<MasteryTier> tiers) {
    }

    public enum CrateRewardType { COINS, POINTS, BOOSTER, COSMETIC }

    public record CrateReward(String id, String name, CrateRewardType type, int amount, String icon, int weight) {
    }

    public record CrateConfig(boolean enabled, int duplicateRefundCoins, List<CrateReward> rewards) {
    }

    public record AchievementDefinition(String id, String name, String description, QuestType type, int goal,
                                        int coins, int xp, String icon) {
    }

    public record AchievementsConfig(boolean enabled, List<AchievementDefinition> list) {
    }

    public record Progression(LevelConfig levels, BattlePassConfig battlePass, DoubleWeekendConfig doubleWeekend,
                              BountyConfig bounties, KingdomMasteryConfig kingdomMastery, CrateConfig crate,
                              AchievementsConfig achievements) {
    }

    public record Kits(boolean enabled, List<KitDefinition> list) {
    }

    /** Waarover in de Wachtzaal gestemd kan worden. */
    public record Options(boolean enabled, boolean gamestyle, boolean teamMode, boolean time, boolean weather, boolean specials,
                          boolean health, boolean tempo, double fastFactor) {
    }

    public record SoundDefinition(String sound, float volume, float pitch) {
    }

    public record Effects(List<String> fireworkColors, boolean pedestalParticles) {
    }

    public record Lobby(boolean scoreboard, boolean tablist, boolean disableDamage, boolean disableHunger,
                        int shopSlot, int trailsSlot) {
    }

    public record Chat(boolean enabled, boolean luckpermsPrefix, boolean kingdomPrefix, boolean customPrefix,
                       String format, String kingdomFormat, String defaultColor) {
    }

    public record Tab(boolean prefixesEnabled, boolean luckpermsPrefix, boolean kingdomPrefix, boolean customPrefix,
                      String kingdomFormat) {
    }

    public record KingdomStyleConfig(boolean teamMode, boolean giveArmor, int minProtection, int maxProtection,
                                     int swordSharpness, int goldenApples, int steak) {
    }

    public record ManiaStyleConfig(double tempoFactor, int graceSeconds, int extraLuckyBlocks, int speedAmplifier,
                                   int killSpeedSeconds, int killAbsorptionSeconds, boolean doubleLoot) {
    }

    public record EmpireVsKingdomConfig(String empireId, String empireName, String empirePrefix, String empireColor,
                                        String empireIcon, String empireTrim, boolean giveKingdomGear) {
    }

    public record GameStyles(String defaultStyle, KingdomStyleConfig kingdom, ManiaStyleConfig mania,
                             EmpireVsKingdomConfig empireVsKingdom) {
    }

    public record CosmeticDefinition(String id, String name, String value, String color, String icon, int price) {
    }

    public record Cosmetics(boolean enabled, List<CosmeticDefinition> chatColors, List<CosmeticDefinition> prefixes,
                            List<CosmeticDefinition> arrowTrails, List<CosmeticDefinition> killEffects,
                            List<CosmeticDefinition> winEffects, List<CosmeticDefinition> trimPatterns,
                            List<CosmeticDefinition> killSounds, List<CosmeticDefinition> killMessages) {
    }

    public record WeeklyTournament(boolean enabled, java.time.DayOfWeek day, java.time.LocalTime time,
                                   java.time.ZoneId timezone, String gamestyle, String arena,
                                   List<Integer> announceMinutes, int registrationSeconds, int minPlayers,
                                   RewardSet winReward, RewardSet participationReward) {
    }

    private static final Pattern KINGDOM_ID = Pattern.compile("[a-z0-9_-]{1,24}");

    private final Storage storage;
    private final Timers timers;
    private final EarlyLeave earlyLeave;
    private final Border border;
    private final Feast feast;
    private final Deathmatch deathmatch;
    private final int combatTagSeconds;
    private final Spectator spectator;
    private final int waitingRadius;
    private final Chests chests;
    private final Protection protection;
    private final Crown crown;
    private final Broadcasts broadcasts;
    private final ReturnTarget returnTarget;
    private final Rewards rewards;
    private final Kingdoms kingdoms;
    private final List<RankDefinition> ranks;
    private final List<String> commandWhitelist;
    private final Ui ui;
    private final MapVote mapVote;
    private final String spawnWaitingRoom;
    private final Specials specials;
    private final Kits kits;
    private final Options options;
    private final Airdrops airdrops;
    private final Parties parties;
    private final KillStreaks killStreaks;
    private final AntiStalling antiStalling;
    private final Holograms holograms;
    private final Quests quests;
    private final Map<String, SoundDefinition> sounds;
    private final Effects effects;
    private final Lobby lobby;
    private final Chat chat;
    private final Tab tab;
    private final GameStyles gameStyles;
    private final Cosmetics cosmetics;
    private final WeeklyTournament weeklyTournament;
    private final Progression progression;

    private PluginConfig(ConfigReader r, ConfigurationSection kingdomsRoot, ConfigurationSection ranksRoot,
                         ConfigurationSection prefixesRoot, ConfigurationSection questsRoot,
                         ConfigurationSection progressionRoot, ConfigIssues issues) {
        ConfigReader st = r.child("storage");
        ConfigReader my = st.child("mysql");
        this.storage = new Storage(
                st.enumValue("type", StorageType.class, StorageType.SQLITE),
                st.string("sqlite-file", "toernooi.db"),
                sanitizePrefix(st, st.string("table-prefix", "toernooi_")),
                my.string("host", "localhost"),
                my.integer("port", 3306, 1, 65535),
                my.string("database", "kingdom"),
                my.string("username", "root"),
                my.string("password", ""),
                my.integer("pool-size", 4, 1, 32));

        ConfigReader t = r.child("timers");
        int lobby = t.integer("lobby-countdown", 60, 5, 600);
        this.timers = new Timers(
                lobby,
                Math.min(lobby, t.integer("full-countdown", 10, 3, 600)),
                t.integer("pregame", 15, 3, 120),
                t.integer("grace", 60, 0, 600),
                t.integer("ending", 12, 3, 120),
                sortedCopy(t.intList("refills", List.of(420, 900), 1, 86_400)),
                t.integer("max-game-time", 1500, 60, 86_400));

        this.earlyLeave = r.child("pedestal").enumValue("early-leave", EarlyLeave.class, EarlyLeave.TELEPORT_BACK);

        ConfigReader b = r.child("border");
        List<BorderPhase> phases = new ArrayList<>();
        List<Map<?, ?>> rawPhases = b.mapList("phases");
        for (int i = 0; i < rawPhases.size(); i++) {
            Map<?, ?> map = rawPhases.get(i);
            Integer at = asInt(map.get("at"));
            Double size = asDouble(map.get("size"));
            Integer duration = asInt(map.get("duration"));
            if (at == null || size == null || duration == null || at < 0 || size <= 0 || size > 1 || duration < 0) {
                b.warn("phases[" + i + "]", "heeft 'at' (>=0), 'size' (0..1] en 'duration' (>=0) nodig. Fase overgeslagen.");
                continue;
            }
            phases.add(new BorderPhase(at, size, duration));
        }
        phases.sort(Comparator.comparingInt(BorderPhase::at));
        this.border = new Border(
                b.bool("enabled", true),
                b.decimal("damage-per-block", 0.5, 0, 100),
                b.decimal("damage-buffer", 2.0, 0, 100),
                b.integer("warning-distance", 10, 0, 1000),
                List.copyOf(phases));

        ConfigReader f = r.child("feast");
        this.feast = new Feast(
                f.bool("enabled", true),
                f.integer("at", 600, 1, 86_400),
                f.integer("announce-before", 60, 0, 3600),
                f.integer("chests", 8, 1, 32),
                f.integer("radius", 4, 1, 32),
                f.string("tier", "gastmaal"));

        ConfigReader d = r.child("deathmatch");
        this.deathmatch = new Deathmatch(
                d.integer("players", 3, 2, 100),
                d.integer("countdown", 10, 3, 120),
                d.integer("border-size", 50, 5, 10_000),
                d.integer("max-duration", 180, 10, 3600),
                d.integer("final-size", 6, 1, 1000),
                d.integer("shrink-time", 60, 1, 3600),
                d.decimal("overtime-damage", 1.0, 0.1, 100));

        this.combatTagSeconds = r.child("combat").integer("tag-seconds", 15, 1, 300);

        ConfigReader sp = r.child("spectator");
        this.spectator = new Spectator(
                sp.enumValue("mode", SpectatorMode.class, SpectatorMode.FLY),
                sp.enumValue("tab", TabStyle.class, TabStyle.GRAY));

        this.waitingRadius = r.child("waiting-room").integer("radius", 40, 3, 10_000);

        ConfigReader c = r.child("chests");
        this.chests = new Chests(
                c.integer("scan-radius", 150, 8, 2000),
                c.integer("schatkamer-radius", 10, 0, 500));

        ConfigReader p = r.child("protection");
        this.protection = new Protection(
                materials(p, "breakable"),
                materials(p, "placeable"),
                p.bool("tnt-auto-ignite", true),
                p.integer("tnt-fuse-ticks", 40, 1, 400),
                p.bool("fire-spread", false));

        ConfigReader cr = r.child("crown");
        this.crown = new Crown(
                cr.bool("enabled", true),
                cr.bool("keep-item", false),
                cr.integer("firework-seconds", 6, 0, 60));

        ConfigReader bc = r.child("broadcast");
        this.broadcasts = new Broadcasts(bc.bool("win-server-wide", true), bc.bool("start-server-wide", false));

        this.returnTarget = r.child("return").enumValue("target", ReturnTarget.class, ReturnTarget.LOBBY);

        ConfigReader rw = r.child("rewards");
        this.rewards = new Rewards(rewardSet(rw.child("win")), rewardSet(rw.child("kill")), rewardSet(rw.child("participation")));

        ConfigReader kingdomsReader = kingdomsRoot != null && (kingdomsRoot.isConfigurationSection("kingdoms") || kingdomsRoot.contains("list"))
                ? (kingdomsRoot.isConfigurationSection("kingdoms")
                    ? new ConfigReader(kingdomsRoot, "kingdoms.yml", issues).child("kingdoms")
                    : new ConfigReader(kingdomsRoot, "kingdoms.yml", issues))
                : r.child("kingdoms");
        this.kingdoms = parseKingdoms(kingdomsReader);

        ConfigReader ranksReader = ranksRoot != null && ranksRoot.contains("ranks")
                ? new ConfigReader(ranksRoot, "ranks.yml", issues)
                : r;
        List<RankDefinition> rankList = new ArrayList<>();
        List<Map<?, ?>> rawRanks = ranksReader.mapList("ranks");
        for (int i = 0; i < rawRanks.size(); i++) {
            Map<?, ?> map = rawRanks.get(i);
            Integer wins = asInt(map.get("wins"));
            Object title = map.get("title");
            if (wins == null || wins < 0 || title == null) {
                ranksReader.warn("ranks[" + i + "]", "heeft 'wins' (>=0) en 'title' nodig. Rang overgeslagen.");
                continue;
            }
            rankList.add(new RankDefinition(wins, String.valueOf(title)));
        }
        rankList.sort(Comparator.comparingInt(RankDefinition::wins));
        this.ranks = List.copyOf(rankList);

        List<String> whitelist = new ArrayList<>();
        for (String command : r.stringList("command-whitelist", List.of("toernooi", "hg"))) {
            String normalized = command.trim().toLowerCase(Locale.ROOT);
            if (normalized.startsWith("/")) {
                normalized = normalized.substring(1);
            }
            if (!normalized.isEmpty()) {
                whitelist.add(normalized);
            }
        }
        if (!whitelist.contains("toernooi")) {
            whitelist.add("toernooi");
        }
        if (!whitelist.contains("hg")) {
            whitelist.add("hg");
        }
        this.commandWhitelist = List.copyOf(whitelist);

        ConfigReader u = r.child("ui");
        this.ui = new Ui(
                u.string("server-ip", "play.thekingdomserver.nl"),
                u.bool("scoreboard", true),
                u.bool("bossbar", true),
                u.bool("tablist", true));

        ConfigReader mv = r.child("map-vote");
        this.mapVote = new MapVote(
                mv.bool("enabled", true),
                mv.integer("seconds", 30, 5, 600),
                mv.integer("min-players", 2, 1, 200),
                mv.integer("hotbar-slot", 4, 0, 8));

        this.spawnWaitingRoom = r.child("spawn").string("waiting-room", "").trim().toLowerCase(Locale.ROOT);

        this.specials = parseSpecials(r.child("specials"));
        this.kits = parseKits(r.child("kits"));
        ConfigReader op = r.child("options");
        this.options = new Options(
                op.bool("enabled", true),
                op.bool("gamestyle", true),
                op.bool("team-mode", true),
                op.bool("time", true),
                op.bool("weather", true),
                op.bool("specials", true),
                op.bool("health", true),
                op.bool("tempo", true),
                op.decimal("fast-factor", 0.6, 0.2, 1.0));

        ConfigReader ad = r.child("airdrops");
        this.airdrops = new Airdrops(
                ad.bool("enabled", true),
                sortedCopy(ad.intList("times", List.of(300, 720), 1, 86_400)),
                ad.string("tier", "airdrop"),
                ad.integer("fall-height", 40, 5, 200));

        ConfigReader pa = r.child("parties");
        this.parties = new Parties(
                pa.bool("enabled", true),
                pa.integer("max-size", 3, 2, 16),
                pa.integer("invite-seconds", 60, 10, 600),
                pa.bool("allies", true));

        ConfigReader ks = r.child("kill-streaks");
        this.killStreaks = new KillStreaks(
                ks.bool("enabled", true),
                sortedCopy(ks.intList("announce-at", List.of(3, 5, 7, 10), 2, 1000)),
                ks.integer("server-wide-from", 5, 2, 1000),
                ks.integer("bonus-from", 3, 2, 1000),
                ks.integer("bonus-points", 5, 0, 10_000),
                ks.integer("shutdown-from", 3, 2, 1000),
                ks.integer("shutdown-points", 15, 0, 10_000));

        ConfigReader as = r.child("anti-stalling");
        this.antiStalling = new AntiStalling(
                as.bool("enabled", true),
                as.integer("max-players", 3, 2, 100),
                as.integer("seconds", 60, 10, 3600),
                as.integer("radius", 6, 1, 100));

        ConfigReader ho = r.child("holograms");
        this.holograms = new Holograms(ho.integer("refresh-seconds", 60, 10, 3600), ho.integer("size", 10, 3, 15));

        ConfigReader quFile = questsRoot != null ? new ConfigReader(questsRoot, "quests.yml", issues) : null;
        ConfigReader qu = quFile != null && questsRoot.isConfigurationSection("quests")
                ? quFile.child("quests") : r.child("quests");
        ConfigReader streakReader = quFile != null && questsRoot.isConfigurationSection("daily-streak")
                ? quFile.child("daily-streak") : r.child("daily-streak");
        this.quests = new Quests(
                qu.bool("enabled", true),
                qu.integer("daily-count", 3, 0, 9),
                qu.integer("weekly-count", 3, 0, 9),
                qu.integer("reroll-cost", 50, 0, 100_000),
                parseQuestBonus(qu.child("daily-bonus"), 100, 50, 100, 0),
                parseQuestBonus(qu.child("weekly-bonus"), 400, 200, 400, 1),
                quests(qu, "daily"),
                quests(qu, "weekly"),
                parseDailyStreak(streakReader));

        Map<String, SoundDefinition> soundMap = new LinkedHashMap<>();
        ConfigurationSection soundSection = r.root().getConfigurationSection("sounds");
        if (soundSection != null) {
            for (String key : soundSection.getKeys(false)) {
                ConfigReader s = r.child("sounds." + key);
                soundMap.put(key, new SoundDefinition(
                        s.string("sound", ""),
                        (float) s.decimal("volume", 1.0, 0, 10),
                        (float) s.decimal("pitch", 1.0, 0.5, 2.0)));
            }
        }
        this.sounds = Collections.unmodifiableMap(soundMap);

        ConfigReader e = r.child("effects");
        this.effects = new Effects(
                e.stringList("firework-colors", List.of("#D4A017", "#8B0000", "#F1E3C6")),
                e.bool("pedestal-particles", true));

        ConfigReader lb = r.child("lobby");
        this.lobby = new Lobby(
                lb.bool("scoreboard", true),
                lb.bool("tablist", true),
                lb.bool("disable-damage", true),
                lb.bool("disable-hunger", true),
                lb.integer("shop-slot", 2, -1, 8),
                lb.integer("trails-slot", 6, -1, 8));

        ConfigReader prefReader = prefixesRoot != null ? new ConfigReader(prefixesRoot, "prefixes.yml", issues) : null;
        ConfigReader ch = prefReader != null && prefixesRoot.isConfigurationSection("chat")
                ? prefReader.child("chat") : r.child("chat");
        this.chat = new Chat(
                ch.bool("enabled", true),
                ch.bool("luckperms-prefix", true),
                ch.bool("kingdom-prefix", true),
                ch.bool("custom-prefix", true),
                ch.string("format", "<kingdom_prefix><lp_prefix><custom_prefix><name><gray>: <message>"),
                ch.string("kingdom-format", "<kingdom> "),
                ch.string("default-color", "<gray>"));

        ConfigReader tb = prefReader != null && prefixesRoot.isConfigurationSection("tab")
                ? prefReader.child("tab") : r.child("tab");
        this.tab = new Tab(
                tb.bool("prefixes-enabled", true),
                tb.bool("luckperms-prefix", true),
                tb.bool("kingdom-prefix", true),
                tb.bool("custom-prefix", true),
                tb.string("kingdom-format", "<kingdom> "));

        this.gameStyles = parseGameStyles(r.child("gamestyles"));
        this.cosmetics = parseCosmetics(r.child("cosmetics"), prefReader);
        this.weeklyTournament = parseWeeklyTournament(r.child("weekly-tournament"));
        ConfigReader progReader = progressionRoot != null
                ? new ConfigReader(progressionRoot, "progression.yml", issues)
                : r;
        this.progression = parseProgression(progReader);
    }

    public static PluginConfig load(ConfigurationSection root, ConfigIssues issues) {
        return load(root, null, null, null, null, null, issues);
    }

    public static PluginConfig load(ConfigurationSection root, ConfigurationSection kingdomsRoot,
                                    ConfigurationSection ranksRoot, ConfigurationSection prefixesRoot,
                                    ConfigIssues issues) {
        return load(root, kingdomsRoot, ranksRoot, prefixesRoot, null, null, issues);
    }

    public static PluginConfig load(ConfigurationSection root, ConfigurationSection kingdomsRoot,
                                    ConfigurationSection ranksRoot, ConfigurationSection prefixesRoot,
                                    ConfigurationSection questsRoot, ConfigurationSection progressionRoot,
                                    ConfigIssues issues) {
        return new PluginConfig(new ConfigReader(root, "config.yml", issues), kingdomsRoot, ranksRoot, prefixesRoot,
                questsRoot, progressionRoot, issues);
    }

    private static String sanitizePrefix(ConfigReader reader, String prefix) {
        if (!prefix.matches("[A-Za-z0-9_]{0,32}")) {
            reader.warn("table-prefix", "mag alleen letters, cijfers en '_' bevatten. Standaard 'toernooi_' wordt gebruikt.");
            return "toernooi_";
        }
        return prefix;
    }

    private static List<Integer> sortedCopy(List<Integer> values) {
        List<Integer> copy = new ArrayList<>(values);
        Collections.sort(copy);
        return List.copyOf(copy);
    }

    private static RewardSet rewardSet(ConfigReader reader) {
        return new RewardSet(
                reader.decimal("money", 0, 0, 1_000_000_000),
                reader.integer("points", 0, 0, 1_000_000),
                reader.integer("coins", 0, 0, 1_000_000),
                reader.stringList("commands", List.of()));
    }

    private static GameStyles parseGameStyles(ConfigReader reader) {
        ConfigReader k = reader.child("kingdom");
        int minProt = k.integer("min-protection", 2, 0, 4);
        int maxProt = Math.max(minProt, k.integer("max-protection", 3, 0, 4));
        KingdomStyleConfig kingdom = new KingdomStyleConfig(
                k.bool("team-mode", true),
                k.bool("give-armor", true),
                minProt,
                maxProt,
                k.integer("sword-sharpness", 1, 0, 5),
                k.integer("golden-apples", 2, 0, 16),
                k.integer("steak", 8, 0, 64));
        ConfigReader m = reader.child("mania");
        ManiaStyleConfig mania = new ManiaStyleConfig(
                m.decimal("tempo-factor", 0.65, 0.2, 1.0),
                m.integer("grace-seconds", 20, 0, 300),
                m.integer("extra-lucky-blocks", 5, 0, 30),
                m.integer("speed-amplifier", 0, 0, 5),
                m.integer("kill-speed-seconds", 8, 0, 60),
                m.integer("kill-absorption-seconds", 10, 0, 60),
                m.bool("double-loot", true));
        ConfigReader e = reader.child("empire-vs-kingdom");
        EmpireVsKingdomConfig evk = new EmpireVsKingdomConfig(
                e.string("empire-id", "empire").trim().toLowerCase(Locale.ROOT),
                e.string("empire-name", "<dark_red>EMPIRE"),
                e.string("empire-prefix", "<gray>[<dark_red>EMPIRE<gray>]"),
                e.string("empire-color", "red"),
                e.string("empire-icon", "RED_BANNER"),
                e.string("empire-trim", "REDSTONE"),
                e.bool("give-kingdom-gear", true));
        return new GameStyles(reader.string("default", "normaal").trim().toLowerCase(Locale.ROOT), kingdom, mania, evk);
    }

    private static Cosmetics parseCosmetics(ConfigReader reader, ConfigReader prefixesFile) {
        List<CosmeticDefinition> chatColors = prefixesFile != null && prefixesFile.root().isConfigurationSection("chat-colors")
                ? parseCosmeticList(prefixesFile, "chat-colors", "tag", "PAPER")
                : parseCosmeticList(reader, "chat-colors", "tag", "PAPER");
        List<CosmeticDefinition> prefixes = prefixesFile != null && prefixesFile.root().isConfigurationSection("prefixes")
                ? parseCosmeticList(prefixesFile, "prefixes", "display", "NAME_TAG")
                : parseCosmeticList(reader, "prefixes", "display", "NAME_TAG");
        return new Cosmetics(
                reader.bool("enabled", true),
                chatColors,
                prefixes,
                parseCosmeticList(reader, "arrow-trails", "particle", "ARROW"),
                parseCosmeticList(reader, "kill-effects", "effect", "DIAMOND_SWORD"),
                parseCosmeticList(reader, "win-effects", "effect", "FIREWORK_ROCKET"),
                parseCosmeticList(reader, "trim-patterns", "pattern", "SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE"),
                parseCosmeticList(reader, "kill-sounds", "sound", "BELL"),
                parseCosmeticList(reader, "kill-messages", "message", "PAPER"));
    }

    private static QuestBonus parseQuestBonus(ConfigReader r, int defCoins, int defPoints, int defXp, int defKeys) {
        return new QuestBonus(
                r.integer("coins", defCoins, 0, 1_000_000),
                r.integer("points", defPoints, 0, 1_000_000),
                r.integer("xp", defXp, 0, 1_000_000),
                r.integer("keys", defKeys, 0, 100));
    }

    private static DailyStreakConfig parseDailyStreak(ConfigReader r) {
        List<DailyStreakDay> days = new ArrayList<>();
        List<Map<?, ?>> raw = r.mapList("days");
        for (int i = 0; i < raw.size(); i++) {
            Map<?, ?> m = raw.get(i);
            Integer day = asInt(m.get("day"));
            int d = day != null && day > 0 ? day : i + 1;
            days.add(new DailyStreakDay(
                    d,
                    intOr(m.get("coins"), 25),
                    intOr(m.get("points"), 10),
                    intOr(m.get("xp"), 25),
                    intOr(m.get("keys"), 0),
                    intOr(m.get("booster-minutes"), 0)));
        }
        if (days.isEmpty()) {
            days.add(new DailyStreakDay(1, 25, 10, 25, 0, 0));
        }
        days.sort(Comparator.comparingInt(DailyStreakDay::day));
        return new DailyStreakConfig(r.bool("enabled", true), List.copyOf(days));
    }

    private static int intOr(Object value, int fallback) {
        Integer parsed = asInt(value);
        return parsed == null ? fallback : Math.max(0, parsed);
    }

    private static java.time.LocalTime parseTime(ConfigReader r, String key, String fallback) {
        String raw = r.string(key, fallback).trim();
        try {
            return java.time.LocalTime.parse(raw);
        } catch (java.time.format.DateTimeParseException ex) {
            r.warn(key, "ongeldige tijd '" + raw + "'; " + fallback + " wordt gebruikt.");
            return java.time.LocalTime.parse(fallback);
        }
    }

    private static java.time.ZoneId parseZone(ConfigReader r, String key, String fallback) {
        String raw = r.string(key, fallback).trim();
        try {
            return java.time.ZoneId.of(raw);
        } catch (java.time.DateTimeException ex) {
            r.warn(key, "ongeldige tijdzone '" + raw + "'; " + fallback + " wordt gebruikt.");
            return java.time.ZoneId.of(fallback);
        }
    }

    private static Progression parseProgression(ConfigReader r) {
        ConfigReader lv = r.child("levels");
        ConfigReader xpr = lv.child("xp-rewards");
        LevelConfig levels = new LevelConfig(
                lv.bool("enabled", true),
                lv.integer("max-level", 100, 5, 1000),
                lv.integer("max-prestige", 5, 0, 50),
                lv.integer("base-xp", 100, 10, 100_000),
                lv.integer("xp-per-level", 40, 0, 100_000),
                lv.integer("prestige-coin-bonus-percent", 5, 0, 50),
                xpr.integer("game", 15, 0, 10_000),
                xpr.integer("kill", 25, 0, 10_000),
                xpr.integer("win", 100, 0, 10_000),
                xpr.integer("top3", 40, 0, 10_000),
                xpr.integer("chest", 2, 0, 10_000),
                xpr.integer("first-blood", 35, 0, 10_000),
                lv.integer("milestone-coins", 100, 0, 100_000),
                lv.integer("milestone-points", 50, 0, 100_000));

        ConfigReader bp = r.child("battle-pass");
        BattlePassConfig battlePass = new BattlePassConfig(
                bp.bool("enabled", true),
                bp.integer("tiers", 30, 5, 100),
                bp.integer("xp-per-tier", 250, 25, 100_000));

        ConfigReader dw = r.child("double-weekend");
        DoubleWeekendConfig doubleWeekend = new DoubleWeekendConfig(
                dw.bool("enabled", true),
                dw.enumValue("start-day", java.time.DayOfWeek.class, java.time.DayOfWeek.FRIDAY),
                parseTime(dw, "start-time", "18:00"),
                dw.enumValue("end-day", java.time.DayOfWeek.class, java.time.DayOfWeek.SUNDAY),
                parseTime(dw, "end-time", "23:59"),
                parseZone(dw, "timezone", "Europe/Amsterdam"),
                dw.decimal("coin-multiplier", 2.0, 1.0, 10.0),
                dw.decimal("xp-multiplier", 2.0, 1.0, 10.0));

        ConfigReader bn = r.child("bounties");
        BountyConfig bounties = new BountyConfig(
                bn.bool("enabled", true),
                bn.integer("streak-start", 3, 2, 50),
                bn.integer("base-coins", 50, 1, 100_000),
                bn.integer("per-kill-coins", 25, 0, 100_000),
                bn.integer("max-coins", 300, 1, 1_000_000),
                bn.integer("min-manual-coins", 25, 1, 100_000));

        ConfigReader km = r.child("kingdom-mastery");
        List<MasteryTier> masteryTiers = new ArrayList<>();
        for (Map<?, ?> m : km.mapList("tiers")) {
            Object name = m.get("name");
            Integer xp = asInt(m.get("xp"));
            if (name != null && xp != null && xp > 0) {
                masteryTiers.add(new MasteryTier(String.valueOf(name), xp, intOr(m.get("coins"), 50)));
            }
        }
        masteryTiers.sort(Comparator.comparingInt(MasteryTier::xp));
        KingdomMasteryConfig kingdomMastery = new KingdomMasteryConfig(
                km.bool("enabled", true),
                km.integer("xp-game", 20, 0, 10_000),
                km.integer("xp-kill", 15, 0, 10_000),
                km.integer("xp-win", 80, 0, 10_000),
                List.copyOf(masteryTiers));

        ConfigReader cr = r.child("crate");
        List<CrateReward> crateRewards = new ArrayList<>();
        for (Map<?, ?> m : cr.mapList("rewards")) {
            Object id = m.get("id");
            Object name = m.get("name");
            Object rawType = m.get("type");
            if (id == null || name == null || rawType == null) {
                continue;
            }
            CrateRewardType type;
            try {
                type = CrateRewardType.valueOf(String.valueOf(rawType).trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                continue;
            }
            int weight = intOr(m.get("weight"), 10);
            if (weight > 0) {
                crateRewards.add(new CrateReward(String.valueOf(id), String.valueOf(name), type,
                        intOr(m.get("amount"), 1), m.get("icon") == null ? "CHEST" : String.valueOf(m.get("icon")), weight));
            }
        }
        CrateConfig crate = new CrateConfig(cr.bool("enabled", true), cr.integer("duplicate-refund-coins", 150, 0, 100_000), List.copyOf(crateRewards));

        ConfigReader ac = r.child("achievements");
        List<AchievementDefinition> achievements = new ArrayList<>();
        ConfigurationSection acList = ac.root().getConfigurationSection("list");
        if (acList != null) {
            for (String id : acList.getKeys(false)) {
                if (!KINGDOM_ID.matcher(id).matches()) {
                    continue;
                }
                ConfigReader a = ac.child("list." + id);
                if (!a.root().contains("type")) {
                    continue;
                }
                achievements.add(new AchievementDefinition(
                        id,
                        a.string("name", id),
                        a.string("description", ""),
                        a.enumValue("type", QuestType.class, QuestType.KILLS),
                        a.integer("goal", 1, 1, 100_000),
                        a.integer("coins", 100, 0, 1_000_000),
                        a.integer("xp", 100, 0, 1_000_000),
                        a.string("icon", "GOLD_INGOT")));
            }
        }
        return new Progression(levels, battlePass, doubleWeekend, bounties, kingdomMastery, crate,
                new AchievementsConfig(ac.bool("enabled", true), List.copyOf(achievements)));
    }

    private static List<CosmeticDefinition> parseCosmeticList(ConfigReader reader, String path, String valueKey, String defaultIcon) {
        List<CosmeticDefinition> list = new ArrayList<>();
        ConfigurationSection section = reader.root().getConfigurationSection(path);
        if (section == null) {
            return List.of();
        }
        for (String id : section.getKeys(false)) {
            if (!KINGDOM_ID.matcher(id).matches()) {
                reader.warn(path + "." + id, "cosmetic-ID mag alleen kleine letters, cijfers, '-' en '_' bevatten. Overgeslagen.");
                continue;
            }
            ConfigReader c = reader.child(path + "." + id);
            list.add(new CosmeticDefinition(
                    id,
                    c.string("name", id),
                    c.string(valueKey, ""),
                    c.string("color", ""),
                    c.string("icon", defaultIcon),
                    c.integer("price", 100, 0, 10_000_000)));
        }
        return List.copyOf(list);
    }

    private static WeeklyTournament parseWeeklyTournament(ConfigReader reader) {
        java.time.DayOfWeek day = reader.enumValue("day", java.time.DayOfWeek.class, java.time.DayOfWeek.SATURDAY);
        String rawTime = reader.string("time", "19:00").trim();
        java.time.LocalTime time;
        try {
            time = java.time.LocalTime.parse(rawTime);
        } catch (java.time.format.DateTimeParseException ex) {
            reader.warn("time", "ongeldige tijd '" + rawTime + "' (gebruik HH:mm); 19:00 wordt gebruikt.");
            time = java.time.LocalTime.of(19, 0);
        }
        String rawZone = reader.string("timezone", "Europe/Amsterdam").trim();
        java.time.ZoneId zone;
        try {
            zone = java.time.ZoneId.of(rawZone);
        } catch (java.time.DateTimeException ex) {
            reader.warn("timezone", "ongeldige tijdzone '" + rawZone + "'; Europe/Amsterdam wordt gebruikt.");
            zone = java.time.ZoneId.of("Europe/Amsterdam");
        }
        List<Integer> announces = new ArrayList<>(reader.intList("announce-minutes", List.of(60, 30, 15, 5, 1), 1, 10_080));
        announces.sort(Comparator.reverseOrder());
        ConfigReader rw = reader.child("rewards");
        return new WeeklyTournament(
                reader.bool("enabled", true),
                day,
                time,
                zone,
                reader.string("gamestyle", "empire_vs_kingdom").trim().toLowerCase(Locale.ROOT),
                reader.string("arena", "").trim().toLowerCase(Locale.ROOT),
                List.copyOf(announces),
                reader.integer("registration-seconds", 120, 15, 1800),
                reader.integer("min-players", 4, 1, 200),
                rewardSet(rw.child("win")),
                rewardSet(rw.child("participation")));
    }

    /** Uitkomsten van de gelukskist met hun gewicht; onbekende namen worden overgeslagen. */
    public static final List<String> LUCKY_OUTCOMES = List.of(
            "loot", "special", "golden-apples", "heal", "chickens", "fireworks",
            "lightning", "poison", "zombies", "tnt", "launch", "anvil");

    private static Specials parseSpecials(ConfigReader reader) {
        Map<String, Integer> outcomes = new LinkedHashMap<>();
        ConfigurationSection section = reader.root().getConfigurationSection("lucky-block.outcomes");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                if (!LUCKY_OUTCOMES.contains(key)) {
                    reader.warn("lucky-block.outcomes." + key, "onbekende uitkomst; kies uit " + String.join(", ", LUCKY_OUTCOMES) + ".");
                    continue;
                }
                int weight = reader.integer("lucky-block.outcomes." + key, 1, 0, 1000);
                if (weight > 0) {
                    outcomes.put(key, weight);
                }
            }
        }
        if (outcomes.isEmpty()) {
            for (String key : LUCKY_OUTCOMES) {
                outcomes.put(key, 1);
            }
        }
        return new Specials(
                reader.bool("enabled", true),
                reader.decimal("cannon-damage", 16, 1, 40),
                reader.integer("jump-boots-charges", 3, 1, 20),
                reader.integer("grappling-hook-uses", 5, 1, 50),
                reader.decimal("smoke-radius", 5, 1, 20),
                reader.integer("smoke-seconds", 4, 1, 30),
                reader.integer("horn-seconds", 8, 1, 60),
                reader.integer("lucky-block.per-game", 5, 0, 50),
                Collections.unmodifiableMap(outcomes));
    }

    private static List<EffectSpec> effects(ConfigReader reader, String path) {
        List<EffectSpec> list = new ArrayList<>();
        List<Map<?, ?>> raw = reader.mapList(path);
        for (int i = 0; i < raw.size(); i++) {
            EffectSpec spec = effect(reader, path + "[" + i + "]", raw.get(i));
            if (spec != null) {
                list.add(spec);
            }
        }
        return List.copyOf(list);
    }

    private static EffectSpec effect(ConfigReader reader, String path, Map<?, ?> map) {
        Object type = map.get("type");
        Integer seconds = asInt(map.get("seconds"));
        Integer amplifier = asInt(map.get("amplifier"));
        if (type == null || seconds == null || seconds < 1) {
            reader.warn(path, "heeft 'type' en 'seconds' (>= 1) nodig; overgeslagen.");
            return null;
        }
        return new EffectSpec(String.valueOf(type).toLowerCase(Locale.ROOT), seconds, amplifier == null ? 0 : Math.max(0, Math.min(9, amplifier)));
    }

    private static Kits parseKits(ConfigReader reader) {
        List<KitDefinition> list = new ArrayList<>();
        ConfigurationSection section = reader.root().getConfigurationSection("list");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                if (!KINGDOM_ID.matcher(id).matches()) {
                    reader.warn("list." + id, "klasse-ID mag alleen kleine letters, cijfers, '-' en '_' bevatten. Overgeslagen.");
                    continue;
                }
                ConfigReader k = reader.child("list." + id);
                EffectSpec ability = null;
                if (k.root().isConfigurationSection("ability")) {
                    ability = effect(k, "ability", k.root().getConfigurationSection("ability").getValues(false));
                }
                list.add(new KitDefinition(
                        id,
                        k.string("name", id),
                        k.string("icon", "IRON_SWORD"),
                        k.integer("price", 0, 0, 1_000_000),
                        k.stringList("lore", List.of()),
                        k.stringList("items", List.of()),
                        effects(k, "start-effects"),
                        effects(k, "kill-effects"),
                        ability,
                        k.integer("ability.uses", 1, 1, 20),
                        k.bool("tracker", false),
                        k.bool("random-potion", false),
                        upgrades(k)));
            }
        }
        boolean enabled = reader.bool("enabled", true) && !list.isEmpty();
        return new Kits(enabled, List.copyOf(list));
    }

    private static List<KitUpgrade> upgrades(ConfigReader reader) {
        List<KitUpgrade> list = new ArrayList<>();
        List<Map<?, ?>> raw = reader.mapList("upgrades");
        for (int i = 0; i < raw.size(); i++) {
            Map<?, ?> map = raw.get(i);
            Integer price = asInt(map.get("price"));
            if (price == null || price < 0) {
                reader.warn("upgrades[" + i + "]", "heeft een 'price' (>= 0) nodig; dit niveau en de niveaus erna worden overgeslagen.");
                break;
            }
            Integer seconds = asInt(map.get("effect-seconds"));
            Integer uses = asInt(map.get("ability-uses"));
            list.add(new KitUpgrade(price, strings(map.get("lore")), strings(map.get("items")),
                    seconds == null ? 0 : Math.max(0, Math.min(600, seconds)),
                    uses == null ? 0 : Math.max(0, Math.min(20, uses))));
        }
        return List.copyOf(list);
    }

    private static List<String> strings(Object raw) {
        if (raw instanceof List<?> values) {
            return values.stream().filter(java.util.Objects::nonNull).map(String::valueOf).toList();
        }
        return raw == null ? List.of() : List.of(String.valueOf(raw));
    }

    private static List<QuestDefinition> quests(ConfigReader reader, String path) {
        List<QuestDefinition> list = new ArrayList<>();
        ConfigurationSection section = reader.root().getConfigurationSection(path);
        if (section == null) {
            return List.of();
        }
        for (String id : section.getKeys(false)) {
            if (!KINGDOM_ID.matcher(id).matches()) {
                reader.warn(path + "." + id, "opdracht-ID mag alleen kleine letters, cijfers, '-' en '_' bevatten. Overgeslagen.");
                continue;
            }
            ConfigReader q = reader.child(path + "." + id);
            if (!q.root().contains("type")) {
                q.warn("type", "ontbreekt; opdracht overgeslagen.");
                continue;
            }
            list.add(new QuestDefinition(
                    id,
                    q.enumValue("type", QuestType.class, QuestType.KILLS),
                    q.integer("goal", 1, 1, 100_000),
                    q.integer("points", 10, 0, 100_000),
                    q.integer("coins", 20, 0, 100_000),
                    q.integer("xp", 30, 0, 100_000),
                    q.string("name", id),
                    q.string("kingdom", "").trim().toLowerCase(Locale.ROOT)));
        }
        return List.copyOf(list);
    }

    private static Kingdoms parseKingdoms(ConfigReader reader) {
        List<KingdomDefinition> list = new ArrayList<>();
        ConfigurationSection section = reader.root().getConfigurationSection("list");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                if (!KINGDOM_ID.matcher(id).matches()) {
                    reader.warn("list." + id, "kingdom-ID mag alleen kleine letters, cijfers, '-' en '_' bevatten. Kingdom overgeslagen.");
                    continue;
                }
                ConfigReader k = reader.child("list." + id);
                list.add(new KingdomDefinition(
                        id,
                        k.string("name", id),
                        k.string("prefix", ""),
                        k.string("color", "#FFFFFF"),
                        k.string("icon", "WHITE_BANNER"),
                        k.string("trim", ""),
                        k.stringList("lore", List.of())));
            }
        }
        boolean enabled = reader.bool("enabled", true);
        // KINGDOMSTRIJD is de nieuwe naam; RIJKENSTRIJD blijft werken voor oude configs
        KingdomMode mode = "KINGDOMSTRIJD".equalsIgnoreCase(reader.string("mode", "SOLO").trim())
                ? KingdomMode.RIJKENSTRIJD
                : reader.enumValue("mode", KingdomMode.class, KingdomMode.SOLO);
        if (enabled && list.isEmpty()) {
            reader.warn("list", "er zijn geen geldige kingdoms; kingdomkeuze wordt uitgeschakeld.");
            enabled = false;
        }
        if (enabled && mode == KingdomMode.RIJKENSTRIJD && list.size() < 2) {
            reader.warn("mode", "Kingdomstrijd heeft minstens twee kingdoms nodig; SOLO wordt gebruikt.");
            mode = KingdomMode.SOLO;
        }
        return new Kingdoms(enabled, mode, reader.bool("fair-balance", true),
                reader.integer("max-difference", 1, 0, 100), List.copyOf(list));
    }

    private static Set<Material> materials(ConfigReader reader, String path) {
        Set<Material> result = EnumSet.noneOf(Material.class);
        for (String rawPattern : reader.stringList(path, List.of())) {
            String pattern = rawPattern.trim().toUpperCase(Locale.ROOT).replace("MINECRAFT:", "");
            if (pattern.contains("*")) {
                Pattern regex = Pattern.compile(pattern.replace("*", "[A-Z0-9_]*"));
                boolean matched = false;
                for (Material material : Material.values()) {
                    if (!material.name().startsWith("LEGACY_") && regex.matcher(material.name()).matches()) {
                        result.add(material);
                        matched = true;
                    }
                }
                if (!matched) {
                    reader.warn(path, "patroon '" + rawPattern + "' komt met geen enkel blok overeen.");
                }
            } else {
                Material material = Material.matchMaterial(pattern);
                if (material == null || !material.isBlock()) {
                    reader.warn(path, "onbekend blok '" + rawPattern + "' wordt overgeslagen.");
                } else {
                    result.add(material);
                }
            }
        }
        return Collections.unmodifiableSet(result);
    }

    static Integer asInt(Object value) {
        if (value instanceof Number number && number.doubleValue() == Math.rint(number.doubleValue())) {
            return number.intValue();
        }
        return null;
    }

    static Double asDouble(Object value) {
        return value instanceof Number number ? number.doubleValue() : null;
    }

    public Storage storage() {
        return storage;
    }

    public Timers timers() {
        return timers;
    }

    public EarlyLeave earlyLeave() {
        return earlyLeave;
    }

    public Border border() {
        return border;
    }

    public Feast feast() {
        return feast;
    }

    public Deathmatch deathmatch() {
        return deathmatch;
    }

    public int combatTagSeconds() {
        return combatTagSeconds;
    }

    public Spectator spectator() {
        return spectator;
    }

    public int waitingRadius() {
        return waitingRadius;
    }

    public Chests chests() {
        return chests;
    }

    public Protection protection() {
        return protection;
    }

    public Crown crown() {
        return crown;
    }

    public Broadcasts broadcasts() {
        return broadcasts;
    }

    public ReturnTarget returnTarget() {
        return returnTarget;
    }

    public Rewards rewards() {
        return rewards;
    }

    public Kingdoms kingdoms() {
        return kingdoms;
    }

    public List<RankDefinition> ranks() {
        return ranks;
    }

    public List<String> commandWhitelist() {
        return commandWhitelist;
    }

    public Ui ui() {
        return ui;
    }

    /** Kaart waarvan de Wachtzaal de spawn is; leeg = de eerste kaart met een Wachtzaal. */
    public String spawnWaitingRoom() {
        return spawnWaitingRoom;
    }

    public MapVote mapVote() {
        return mapVote;
    }

    public Specials specials() {
        return specials;
    }

    public Kits kits() {
        return kits;
    }

    public Options options() {
        return options;
    }

    public Airdrops airdrops() {
        return airdrops;
    }

    public Parties parties() {
        return parties;
    }

    public KillStreaks killStreaks() {
        return killStreaks;
    }

    public AntiStalling antiStalling() {
        return antiStalling;
    }

    public Holograms holograms() {
        return holograms;
    }

    public Quests quests() {
        return quests;
    }

    public Map<String, SoundDefinition> sounds() {
        return sounds;
    }

    public Effects effects() {
        return effects;
    }

    public Lobby lobby() {
        return lobby;
    }

    public Chat chat() {
        return chat;
    }

    public Tab tab() {
        return tab;
    }

    public GameStyles gameStyles() {
        return gameStyles;
    }

    public Cosmetics cosmetics() {
        return cosmetics;
    }

    public WeeklyTournament weeklyTournament() {
        return weeklyTournament;
    }

    public Progression progression() {
        return progression;
    }
}
