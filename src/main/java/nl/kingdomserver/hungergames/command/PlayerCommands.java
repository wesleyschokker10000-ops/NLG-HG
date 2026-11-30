package nl.kingdomserver.hungergames.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.arena.Arena;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.cosmetic.CosmeticCategory;
import nl.kingdomserver.hungergames.cosmetic.CosmeticService;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.kingdom.Kingdom;
import nl.kingdomserver.hungergames.kingdom.KingdomRegistry;
import nl.kingdomserver.hungergames.progression.AchievementService;
import nl.kingdomserver.hungergames.progression.BattlePassService;
import nl.kingdomserver.hungergames.progression.BountyService;
import nl.kingdomserver.hungergames.progression.CrateService;
import nl.kingdomserver.hungergames.progression.DailyStreakService;
import nl.kingdomserver.hungergames.progression.KingdomMasteryService;
import nl.kingdomserver.hungergames.progression.LevelService;
import nl.kingdomserver.hungergames.quest.QuestService;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.KingdomStatsService;
import nl.kingdomserver.hungergames.stats.PlayerStats;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.stats.RankTitles;
import nl.kingdomserver.hungergames.stats.StatsService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.theme.TimeFormat;
import nl.kingdomserver.hungergames.tournament.WeeklyTournamentService;
import nl.kingdomserver.hungergames.ui.AchievementMenu;
import nl.kingdomserver.hungergames.ui.BattlePassMenu;
import nl.kingdomserver.hungergames.ui.CosmeticCategoryMenu;
import nl.kingdomserver.hungergames.ui.CrateMenu;
import nl.kingdomserver.hungergames.ui.DailyStreakMenu;
import nl.kingdomserver.hungergames.ui.KingdomMasteryMenu;
import nl.kingdomserver.hungergames.ui.LobbyShopMenu;
import nl.kingdomserver.hungergames.ui.QuestMenu;
import nl.kingdomserver.hungergames.util.Tasks;
import nl.kingdomserver.hungergames.vote.MapVoteService;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Commando's voor strijders: inschrijven, verlaten, rijk kiezen, statistieken en eregalerij.
 */
final class PlayerCommands {

    private static final int TOP_SIZE = 10;

    private final CommandSupport support;
    private final Herald herald;
    private final ArenaManager arenas;
    private final JoinFeedback joins;
    private final StatsService stats;
    private final Supplier<RankTitles> ranks;
    private final Supplier<KingdomRegistry> kingdoms;
    private final Tasks tasks;
    private final MapVoteService votes;
    private final PointsService points;
    private final CoinService coins;
    private final CosmeticService cosmetics;
    private final SoundPalette sounds;
    private final QuestService quests;
    private final KingdomStatsService kingdomStats;
    private final WeeklyTournamentService weekly;
    private final ConfigService config;
    private final LevelService levels;
    private final DailyStreakService streaks;
    private final BattlePassService pass;
    private final AchievementService achievements;
    private final BountyService bounties;
    private final KingdomMasteryService mastery;
    private final CrateService crates;

    PlayerCommands(CommandSupport support, JoinFeedback joins, StatsService stats, Supplier<RankTitles> ranks,
                   Supplier<KingdomRegistry> kingdoms, Tasks tasks, MapVoteService votes, PointsService points,
                   CoinService coins, CosmeticService cosmetics, SoundPalette sounds,
                   QuestService quests, KingdomStatsService kingdomStats, WeeklyTournamentService weekly,
                   ConfigService config, LevelService levels, DailyStreakService streaks, BattlePassService pass,
                   AchievementService achievements, BountyService bounties, KingdomMasteryService mastery,
                   CrateService crates) {
        this.support = support;
        this.herald = support.herald();
        this.arenas = support.arenas();
        this.joins = joins;
        this.stats = stats;
        this.ranks = ranks;
        this.kingdoms = kingdoms;
        this.tasks = tasks;
        this.votes = votes;
        this.points = points;
        this.coins = coins;
        this.cosmetics = cosmetics;
        this.sounds = sounds;
        this.quests = quests;
        this.kingdomStats = kingdomStats;
        this.weekly = weekly;
        this.config = config;
        this.levels = levels;
        this.streaks = streaks;
        this.pass = pass;
        this.achievements = achievements;
        this.bounties = bounties;
        this.mastery = mastery;
        this.crates = crates;
    }

    void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("join")
                .then(Commands.argument("arena", StringArgumentType.word())
                        .suggests(support.arenaSuggestions(Arena::enabled))
                        .executes(this::join)));
        root.then(Commands.literal("leave").executes(this::leave));
        root.then(Commands.literal("stem")
                .executes(context -> {
                    support.player(context).ifPresent(votes::openMenu);
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.argument("kaart", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> votes.candidates(votes.participants().size()).stream().map(Arena::name).toList()))
                        .executes(context -> {
                            support.player(context).ifPresent(player -> votes.vote(player, context.getArgument("kaart", String.class)));
                            return Command.SINGLE_SUCCESS;
                        })));
        // "kingdom" is de nieuwe naam; "rijk" blijft werken
        for (String literal : List.of("kingdom", "rijk")) {
            root.then(Commands.literal(literal)
                    .executes(this::kingdomMenu)
                    .then(Commands.argument("rijk", StringArgumentType.word())
                            .suggests(CommandSupport.suggestions(() -> kingdoms.get().ids()))
                            .executes(this::chooseKingdom)));
        }
        root.then(Commands.literal("kijk").executes(this::spectate));
        root.then(Commands.literal("klasse").executes(context -> inGame(context, Game::openKitMenu)));
        root.then(Commands.literal("opties").executes(context -> inGame(context, Game::openOptionMenu)));
        root.then(Commands.literal("mode")
                .then(Commands.literal("solo").executes(context -> inGame(context, (g, p) -> g.extras().vote(p, nl.kingdomserver.hungergames.game.OptionCategory.TEAM_MODE, "solo"))))
                .then(Commands.literal("duo").executes(context -> inGame(context, (g, p) -> g.extras().vote(p, nl.kingdomserver.hungergames.game.OptionCategory.TEAM_MODE, "duo")))));
        root.then(Commands.literal("punten")
                .executes(context -> showPoints(context, null))
                .then(Commands.argument("speler", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                        .executes(context -> showPoints(context, context.getArgument("speler", String.class)))));
        root.then(Commands.literal("stats")
                .executes(context -> stats(context, null))
                .then(Commands.argument("speler", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                        .executes(context -> stats(context, context.getArgument("speler", String.class)))));
        root.then(Commands.literal("opdrachten").executes(context -> {
            support.player(context).ifPresent(player -> QuestMenu.open(quests, herald, player));
            return Command.SINGLE_SUCCESS;
        }));
        root.then(Commands.literal("kingdoms").executes(this::kingdomRanking));
        root.then(Commands.literal("weekkingdoms").executes(this::weeklyKingdomRanking));
        root.then(Commands.literal("daily").executes(context -> {
            support.player(context).ifPresent(p -> DailyStreakMenu.open(streaks, config, herald, p));
            return Command.SINGLE_SUCCESS;
        }));
        root.then(Commands.literal("pas").executes(context -> {
            support.player(context).ifPresent(p -> BattlePassMenu.open(pass, herald, p));
            return Command.SINGLE_SUCCESS;
        }));
        root.then(Commands.literal("level").executes(context -> {
            support.player(context).ifPresent(levels::showInfo);
            return Command.SINGLE_SUCCESS;
        }));
        root.then(Commands.literal("prestige").executes(context -> {
            support.player(context).ifPresent(levels::prestige);
            return Command.SINGLE_SUCCESS;
        }));
        root.then(Commands.literal("prestaties").executes(context -> {
            support.player(context).ifPresent(p -> AchievementMenu.open(achievements, herald, p));
            return Command.SINGLE_SUCCESS;
        }));
        root.then(Commands.literal("mastery").executes(context -> {
            support.player(context).ifPresent(p -> KingdomMasteryMenu.open(mastery, kingdoms.get(), herald, p));
            return Command.SINGLE_SUCCESS;
        }));
        root.then(Commands.literal("crate").executes(context -> {
            support.player(context).ifPresent(p -> CrateMenu.spin(crates, herald, p));
            return Command.SINGLE_SUCCESS;
        }));
        root.then(Commands.literal("coins")
                .executes(context -> showCoins(context, null))
                .then(Commands.argument("speler", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                        .executes(context -> showCoins(context, context.getArgument("speler", String.class)))));
        for (String shopLiteral : List.of("shop", "winkel")) {
            root.then(Commands.literal(shopLiteral).executes(context -> {
                support.player(context).ifPresent(player -> LobbyShopMenu.open(cosmetics, coins, herald, sounds, player));
                return Command.SINGLE_SUCCESS;
            }));
        }
        root.then(Commands.literal("arrowtrails").executes(context -> {
            support.player(context).ifPresent(player -> CosmeticCategoryMenu.open(CosmeticCategory.ARROW_TRAIL, cosmetics, coins, herald, sounds, player));
            return Command.SINGLE_SUCCESS;
        }));
        root.then(Commands.literal("chatkleur").executes(context -> {
            support.player(context).ifPresent(player -> CosmeticCategoryMenu.open(CosmeticCategory.CHAT_COLOR, cosmetics, coins, herald, sounds, player));
            return Command.SINGLE_SUCCESS;
        }));
        root.then(Commands.literal("prefix").executes(context -> {
            support.player(context).ifPresent(player -> CosmeticCategoryMenu.open(CosmeticCategory.PREFIX, cosmetics, coins, herald, sounds, player));
            return Command.SINGLE_SUCCESS;
        }));
        root.then(buildTopCommand("top"));
        root.then(buildTopCommand("leaderboard"));
    }

    LiteralArgumentBuilder<CommandSourceStack> buildTopCommand(String literal) {
        return Commands.literal(literal)
                .executes(context -> top(context, StatsService.TopType.WINS))
                .then(Commands.literal("wins").executes(context -> top(context, StatsService.TopType.WINS)))
                .then(Commands.literal("kills").executes(context -> top(context, StatsService.TopType.KILLS)))
                .then(Commands.literal("deaths").executes(context -> top(context, StatsService.TopType.DEATHS)))
                .then(Commands.literal("kisten").executes(context -> top(context, StatsService.TopType.CHESTS)))
                .then(Commands.literal("chests").executes(context -> top(context, StatsService.TopType.CHESTS)))
                .then(Commands.literal("coins").executes(this::topCoins))
                .then(Commands.literal("punten").executes(this::topPoints));
    }

    int showCoins(CommandContext<CommandSourceStack> context, String name) {
        CommandSender sender = CommandSupport.sender(context);
        OfflinePlayer target;
        if (name == null) {
            Optional<Player> player = support.player(context);
            if (player.isEmpty()) {
                return Command.SINGLE_SUCCESS;
            }
            target = player.get();
        } else {
            target = Bukkit.getOfflinePlayerIfCached(name);
            if (target == null) {
                herald.send(sender, "general.unknown-player", Placeholder.unparsed("player", name));
                return Command.SINGLE_SUCCESS;
            }
        }
        String shown = target.getName() == null ? name : target.getName();
        coins.lookup(target.getUniqueId()).whenCompleteAsync((balance, error) -> {
            if (error != null) {
                herald.send(sender, "general.internal-error");
                return;
            }
            herald.send(sender, "coins.balance", Placeholder.unparsed("player", shown),
                    Placeholder.unparsed("total", String.valueOf(balance)));
        }, tasks.main());
        return Command.SINGLE_SUCCESS;
    }

    private int topCoins(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        coins.top(TOP_SIZE).whenCompleteAsync((entries, error) -> {
            if (error != null) {
                herald.send(sender, "general.internal-error");
                return;
            }
            if (entries.isEmpty()) {
                herald.send(sender, "top.empty");
                return;
            }
            herald.sendPlain(sender, "top.header-coins");
            for (int i = 0; i < entries.size(); i++) {
                herald.sendPlain(sender, "top.entry",
                        Placeholder.unparsed("nr", String.valueOf(i + 1)),
                        Placeholder.unparsed("player", entries.get(i).name()),
                        Placeholder.unparsed("value", String.valueOf(entries.get(i).value())));
            }
        }, tasks.main());
        return Command.SINGLE_SUCCESS;
    }

    private int topPoints(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        points.top(TOP_SIZE).whenCompleteAsync((entries, error) -> {
            if (error != null) {
                herald.send(sender, "general.internal-error");
                return;
            }
            if (entries.isEmpty()) {
                herald.send(sender, "top.empty");
                return;
            }
            herald.sendPlain(sender, "top.header-punten");
            for (int i = 0; i < entries.size(); i++) {
                herald.sendPlain(sender, "top.entry",
                        Placeholder.unparsed("nr", String.valueOf(i + 1)),
                        Placeholder.unparsed("player", entries.get(i).name()),
                        Placeholder.unparsed("value", String.valueOf(entries.get(i).value())));
            }
        }, tasks.main());
        return Command.SINGLE_SUCCESS;
    }

    WeeklyTournamentService weekly() {
        return weekly;
    }

    private int join(CommandContext<CommandSourceStack> context) {
        Optional<Player> player = support.player(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (player.isPresent() && arena.isPresent()) {
            joins.join(player.get(), arena.get());
        }
        return Command.SINGLE_SUCCESS;
    }

    private int leave(CommandContext<CommandSourceStack> context) {
        support.player(context).ifPresent(player -> arenas.gameOf(player).ifPresentOrElse(
                game -> game.leave(player, Game.LeaveReason.COMMAND),
                () -> herald.send(player, "leave.not-in-game")));
        return Command.SINGLE_SUCCESS;
    }

    private int kingdomMenu(CommandContext<CommandSourceStack> context) {
        support.player(context).ifPresent(player -> arenas.gameOf(player).ifPresentOrElse(
                game -> game.openKingdomMenu(player),
                () -> herald.send(player, "leave.not-in-game")));
        return Command.SINGLE_SUCCESS;
    }

    private int chooseKingdom(CommandContext<CommandSourceStack> context) {
        String kingdom = context.getArgument("rijk", String.class).toLowerCase(Locale.ROOT);
        support.player(context).ifPresent(player -> arenas.gameOf(player).ifPresentOrElse(
                game -> game.chooseKingdom(player, kingdom),
                () -> herald.send(player, "leave.not-in-game")));
        return Command.SINGLE_SUCCESS;
    }

    private int inGame(CommandContext<CommandSourceStack> context, java.util.function.BiConsumer<Game, Player> action) {
        support.player(context).ifPresent(player -> arenas.gameOf(player).ifPresentOrElse(
                game -> action.accept(game, player),
                () -> herald.send(player, "leave.not-in-game")));
        return Command.SINGLE_SUCCESS;
    }

    private int showPoints(CommandContext<CommandSourceStack> context, String name) {
        CommandSender sender = CommandSupport.sender(context);
        OfflinePlayer target;
        if (name == null) {
            Optional<Player> player = support.player(context);
            if (player.isEmpty()) {
                return Command.SINGLE_SUCCESS;
            }
            target = player.get();
        } else {
            target = Bukkit.getOfflinePlayerIfCached(name);
            if (target == null) {
                herald.send(sender, "general.unknown-player", Placeholder.unparsed("player", name));
                return Command.SINGLE_SUCCESS;
            }
        }
        String shown = target.getName() == null ? name : target.getName();
        points.lookup(target.getUniqueId()).whenCompleteAsync((balance, error) -> {
            if (error != null) {
                herald.send(sender, "general.internal-error");
                return;
            }
            herald.send(sender, "points.balance", Placeholder.unparsed("player", shown),
                    Placeholder.unparsed("total", String.valueOf(balance)));
        }, tasks.main());
        return Command.SINGLE_SUCCESS;
    }

    private int spectate(CommandContext<CommandSourceStack> context) {
        support.player(context).ifPresent(player -> arenas.gameOf(player).ifPresentOrElse(
                game -> game.openSpectatorMenu(player),
                () -> herald.send(player, "spectator.not-spectating")));
        return Command.SINGLE_SUCCESS;
    }

    private int stats(CommandContext<CommandSourceStack> context, String name) {
        CommandSender sender = CommandSupport.sender(context);
        String target = name;
        if (target == null) {
            Optional<Player> player = support.player(context);
            if (player.isEmpty()) {
                return Command.SINGLE_SUCCESS;
            }
            target = player.get().getName();
        }
        String lookupName = target;
        stats.lookup(lookupName).whenCompleteAsync((found, error) -> {
            if (error != null) {
                herald.send(sender, "general.internal-error");
                return;
            }
            if (found.isEmpty()) {
                herald.send(sender, "stats.not-found", Placeholder.unparsed("player", lookupName));
                return;
            }
            PlayerStats result = found.get();
            herald.sendPlain(sender, "stats.header",
                    Placeholder.unparsed("player", result.name()),
                    Placeholder.component("rank", herald.parse(ranks.get().titleFor(result.wins()))));
            herald.sendList(sender, "stats.lines",
                    Placeholder.unparsed("wins", String.valueOf(result.wins())),
                    Placeholder.unparsed("kills", String.valueOf(result.kills())),
                    Placeholder.unparsed("deaths", String.valueOf(result.deaths())),
                    Placeholder.unparsed("kd", result.killDeathRatio()),
                    Placeholder.unparsed("games", String.valueOf(result.gamesPlayed())),
                    Placeholder.unparsed("longest", TimeFormat.clock(result.longestSurvival())),
                    Placeholder.unparsed("chests", String.valueOf(result.chestsOpened())));
        }, tasks.main());
        return Command.SINGLE_SUCCESS;
    }

    private int weeklyKingdomRanking(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        List<KingdomStatsService.KingdomStats> ranking = mastery.weeklyRanking();
        if (ranking.isEmpty()) {
            herald.send(sender, "mastery.weekly-empty");
            return Command.SINGLE_SUCCESS;
        }
        herald.sendPlain(sender, "mastery.weekly-header", Placeholder.unparsed("week", mastery.currentWeek()));
        KingdomRegistry registry = kingdoms.get();
        for (int i = 0; i < ranking.size(); i++) {
            KingdomStatsService.KingdomStats row = ranking.get(i);
            herald.sendPlain(sender, "kingdom.ranking-entry",
                    Placeholder.unparsed("nr", String.valueOf(i + 1)),
                    Placeholder.component("kingdom", registry.get(row.kingdom()).map(Kingdom::name)
                            .orElse(net.kyori.adventure.text.Component.text(row.kingdom()))),
                    Placeholder.unparsed("wins", String.valueOf(row.wins())),
                    Placeholder.unparsed("kills", String.valueOf(row.kills())),
                    Placeholder.unparsed("players", String.valueOf(row.players())));
        }
        return Command.SINGLE_SUCCESS;
    }

    int placeBounty(CommandContext<CommandSourceStack> context) {
        support.player(context).ifPresent(setter -> {
            Optional<Game> game = arenas.gameOf(setter);
            if (game.isEmpty()) {
                herald.send(setter, "bounty.not-in-game");
                return;
            }
            String targetName = context.getArgument("speler", String.class);
            Player target = Bukkit.getPlayerExact(targetName);
            if (target == null) {
                herald.send(setter, "bounty.invalid-target");
                return;
            }
            int amount = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "coins");
            bounties.placeManual(game.get(), setter, target, amount);
        });
        return Command.SINGLE_SUCCESS;
    }

    private int kingdomRanking(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        List<KingdomStatsService.KingdomStats> ranking = kingdomStats.ranking();
        if (ranking.isEmpty()) {
            herald.send(sender, "kingdom.ranking-empty");
            return Command.SINGLE_SUCCESS;
        }
        herald.sendPlain(sender, "kingdom.ranking-header");
        KingdomRegistry registry = kingdoms.get();
        for (int i = 0; i < ranking.size(); i++) {
            KingdomStatsService.KingdomStats row = ranking.get(i);
            herald.sendPlain(sender, "kingdom.ranking-entry",
                    Placeholder.unparsed("nr", String.valueOf(i + 1)),
                    Placeholder.component("kingdom", registry.get(row.kingdom()).map(Kingdom::name)
                            .orElse(net.kyori.adventure.text.Component.text(row.kingdom()))),
                    Placeholder.unparsed("wins", String.valueOf(row.wins())),
                    Placeholder.unparsed("kills", String.valueOf(row.kills())),
                    Placeholder.unparsed("players", String.valueOf(row.players())));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int top(CommandContext<CommandSourceStack> context, StatsService.TopType type) {
        CommandSender sender = CommandSupport.sender(context);
        stats.top(type, TOP_SIZE).whenCompleteAsync((entries, error) -> {
            if (error != null) {
                herald.send(sender, "general.internal-error");
                return;
            }
            if (entries.isEmpty()) {
                herald.send(sender, "top.empty");
                return;
            }
            String headerKey = switch (type) {
                case WINS -> "top.header-wins";
                case KILLS -> "top.header-kills";
                case DEATHS -> "top.header-deaths";
                case CHESTS -> "top.header-kisten";
            };
            herald.sendPlain(sender, headerKey);
            List<StatsService.TopEntry> list = entries;
            for (int i = 0; i < list.size(); i++) {
                herald.sendPlain(sender, "top.entry",
                        Placeholder.unparsed("nr", String.valueOf(i + 1)),
                        Placeholder.unparsed("player", list.get(i).name()),
                        Placeholder.unparsed("value", String.valueOf(list.get(i).value())));
            }
        }, tasks.main());
        return Command.SINGLE_SUCCESS;
    }
}
