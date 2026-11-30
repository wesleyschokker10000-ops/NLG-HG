package nl.kingdomserver.hungergames.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import nl.kingdomserver.hungergames.arena.Arena;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.cosmetic.CosmeticCategory;
import nl.kingdomserver.hungergames.cosmetic.CosmeticService;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.progression.AchievementService;
import nl.kingdomserver.hungergames.progression.BattlePassService;
import nl.kingdomserver.hungergames.progression.BoosterService;
import nl.kingdomserver.hungergames.progression.CrateService;
import nl.kingdomserver.hungergames.progression.DailyStreakService;
import nl.kingdomserver.hungergames.progression.LevelService;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.PlayerStats;
import nl.kingdomserver.hungergames.stats.RankTitles;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.stats.StatsService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.TimeFormat;
import nl.kingdomserver.hungergames.tournament.WeeklyTournamentService;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Placeholders voor andere plugins (chat, tab, scoreboard):
 * %toernooi_wins%, %toernooi_kills%, %toernooi_rank%, %toernooi_arena_players_&lt;arena&gt;% enzovoort.
 * Deze klasse wordt alleen geladen als PlaceholderAPI aanwezig is.
 */
public final class PlaceholderHook extends PlaceholderExpansion {

    private static final String ARENA_PLAYERS = "arena_players_";
    private static final String ARENA_STATE = "arena_state_";
    private static final String ARENA_MAX = "arena_max_";

    private final Plugin plugin;
    private final StatsService stats;
    private final ArenaManager arenas;
    private final Herald herald;
    private final Supplier<RankTitles> ranks;
    private final PointsService points;
    private final CoinService coins;
    private final CosmeticService cosmetics;
    private final WeeklyTournamentService weekly;
    private final LevelService levels;
    private final DailyStreakService streaks;
    private final BattlePassService pass;
    private final BoosterService boosters;
    private final CrateService crates;
    private final AchievementService achievements;

    public PlaceholderHook(Plugin plugin, StatsService stats, ArenaManager arenas, Herald herald, Supplier<RankTitles> ranks,
                           PointsService points, CoinService coins, CosmeticService cosmetics, WeeklyTournamentService weekly,
                           LevelService levels, DailyStreakService streaks, BattlePassService pass,
                           BoosterService boosters, CrateService crates, AchievementService achievements) {
        this.plugin = plugin;
        this.stats = stats;
        this.arenas = arenas;
        this.herald = herald;
        this.ranks = ranks;
        this.points = points;
        this.coins = coins;
        this.cosmetics = cosmetics;
        this.weekly = weekly;
        this.levels = levels;
        this.streaks = streaks;
        this.pass = pass;
        this.boosters = boosters;
        this.crates = crates;
        this.achievements = achievements;
    }

    @Override
    public String getIdentifier() {
        return "toernooi";
    }

    @Override
    public String getAuthor() {
        return "KingdomServer";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (params.startsWith(ARENA_PLAYERS)) {
            return arenas.arena(params.substring(ARENA_PLAYERS.length())).map(arena -> String.valueOf(arenas.playerCount(arena))).orElse("0");
        }
        if (params.startsWith(ARENA_STATE)) {
            return arenas.arena(params.substring(ARENA_STATE.length()))
                    .map(arena -> plain(herald.render(arenas.stateKey(arena)))).orElse("");
        }
        if (params.startsWith(ARENA_MAX)) {
            return arenas.arena(params.substring(ARENA_MAX.length())).map(Arena::maxPlayers).map(String::valueOf).orElse("0");
        }
        if ("weekly_countdown".equals(params)) {
            return weekly.statusPlain();
        }
        if ("double_weekend".equals(params)) {
            return String.valueOf(boosters.isDoubleWeekend());
        }
        if (player == null) {
            return null;
        }
        Optional<PlayerStats> cached = stats.cached(player.getUniqueId());
        int wins = cached.map(PlayerStats::wins).orElse(0);
        return switch (params) {
            case "wins" -> String.valueOf(wins);
            case "points" -> String.valueOf(points.balance(player.getUniqueId()));
            case "coins" -> String.valueOf(coins.balance(player.getUniqueId()));
            case "level" -> String.valueOf(levels.data(player.getUniqueId()).level());
            case "xp" -> String.valueOf(levels.data(player.getUniqueId()).xp());
            case "prestige" -> levels.prestigeBadge(levels.data(player.getUniqueId()).prestige());
            case "streak" -> String.valueOf(streaks.streak(player.getUniqueId()));
            case "keys" -> String.valueOf(crates.keys(player.getUniqueId()));
            case "pass_tier" -> String.valueOf(pass.unlockedTier(player.getUniqueId()));
            case "achievements" -> achievements.completedCount(player.getUniqueId()) + "/" + achievements.all().size();
            case "kills" -> String.valueOf(cached.map(PlayerStats::kills).orElse(0));
            case "deaths" -> String.valueOf(cached.map(PlayerStats::deaths).orElse(0));
            case "games" -> String.valueOf(cached.map(PlayerStats::gamesPlayed).orElse(0));
            case "kd" -> cached.map(PlayerStats::killDeathRatio).orElse("0.00");
            case "longest" -> TimeFormat.clock(cached.map(PlayerStats::longestSurvival).orElse(0));
            case "chests" -> String.valueOf(cached.map(PlayerStats::chestsOpened).orElse(0));
            case "rank" -> legacy(herald.parse(ranks.get().titleFor(wins)));
            case "rank_plain" -> plain(herald.parse(ranks.get().titleFor(wins)));
            case "prefix" -> cosmetics.equipped(player.getUniqueId(), CosmeticCategory.PREFIX)
                    .map(item -> legacy(herald.parse(item.value()))).orElse("");
            case "chatcolor" -> cosmetics.equipped(player.getUniqueId(), CosmeticCategory.CHAT_COLOR)
                    .map(item -> legacy(item.name())).orElse("");
            case "arrowtrail" -> cosmetics.equipped(player.getUniqueId(), CosmeticCategory.ARROW_TRAIL)
                    .map(item -> plain(item.name())).orElse("");
            case "gamestyle" -> arenas.gameOf(player.getUniqueId())
                    .map(game -> plain(herald.render(game.style().messageKey()))).orElse("");
            case "arena" -> arenas.gameOf(player.getUniqueId()).map(game -> game.arena().name()).orElse("");
            case "kingdom" -> arenas.gameOf(player.getUniqueId())
                    .flatMap(game -> game.kingdomOf(player.getUniqueId()))
                    .map(kingdom -> legacy(kingdom.name())).orElse("");
            case "kingdom_prefix" -> arenas.gameOf(player.getUniqueId())
                    .flatMap(game -> game.kingdomOf(player.getUniqueId()))
                    .map(kingdom -> legacy(kingdom.prefix())).orElse("");
            case "kills_game" -> arenas.gameOf(player.getUniqueId())
                    .flatMap(game -> game.tribute(player.getUniqueId()))
                    .map(tribute -> String.valueOf(tribute.kills())).orElse("0");
            case "in_game" -> String.valueOf(arenas.gameOf(player.getUniqueId()).map(Game::state).isPresent());
            default -> null;
        };
    }

    /** PlaceholderAPI verwacht tekst; kleuren gaan als §-codes mee voor oudere chat-plugins. */
    private static String legacy(Component component) {
        return LegacyComponentSerializer.legacySection().serialize(component);
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }
}
