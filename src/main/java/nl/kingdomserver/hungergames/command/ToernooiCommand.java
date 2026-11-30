package nl.kingdomserver.hungergames.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.arena.Arena;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.arena.ChestScanner;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.cosmetic.CosmeticCategory;
import nl.kingdomserver.hungergames.cosmetic.CosmeticService;
import nl.kingdomserver.hungergames.hologram.HologramService;
import nl.kingdomserver.hungergames.kingdom.KingdomRegistry;
import nl.kingdomserver.hungergames.listener.BuilderMode;
import nl.kingdomserver.hungergames.party.Parties;
import nl.kingdomserver.hungergames.progression.AchievementService;
import nl.kingdomserver.hungergames.progression.BattlePassService;
import nl.kingdomserver.hungergames.progression.BoosterService;
import nl.kingdomserver.hungergames.progression.BountyService;
import nl.kingdomserver.hungergames.progression.CrateService;
import nl.kingdomserver.hungergames.progression.DailyStreakService;
import nl.kingdomserver.hungergames.progression.KingdomMasteryService;
import nl.kingdomserver.hungergames.progression.LevelService;
import nl.kingdomserver.hungergames.quest.QuestService;
import nl.kingdomserver.hungergames.special.SpecialItems;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.KingdomStatsService;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.stats.RankTitles;
import nl.kingdomserver.hungergames.stats.StatsService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.tournament.WeeklyTournamentService;
import nl.kingdomserver.hungergames.ui.AchievementMenu;
import nl.kingdomserver.hungergames.ui.BattlePassMenu;
import nl.kingdomserver.hungergames.ui.CosmeticCategoryMenu;
import nl.kingdomserver.hungergames.ui.CrateMenu;
import nl.kingdomserver.hungergames.ui.DailyStreakMenu;
import nl.kingdomserver.hungergames.ui.KingdomMasteryMenu;
import nl.kingdomserver.hungergames.ui.LobbyShopMenu;
import nl.kingdomserver.hungergames.util.Tasks;
import nl.kingdomserver.hungergames.vote.MapVoteService;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Het hoofdcommand /toernooi (alias /hg), gebouwd met de Brigadier-API van Paper.
 */
public final class ToernooiCommand {

    private final Herald herald;
    private final Logger logger;
    private final ArenaManager arenas;
    private final Supplier<CompletableFuture<Integer>> reloader;
    private final AdminCommands adminCommands;
    private final PlayerCommands playerCommands;
    private final PartyCommands partyCommands;
    private final BuilderMode builders;
    private final CommandSupport support;
    private final CoinService coins;
    private final CosmeticService cosmetics;
    private final SoundPalette sounds;
    private final ConfigService configService;
    private final Supplier<KingdomRegistry> kingdoms;
    private final LevelService levels;
    private final DailyStreakService streaks;
    private final BattlePassService pass;
    private final AchievementService achievements;
    private final KingdomMasteryService mastery;
    private final CrateService crates;

    public ToernooiCommand(Herald herald, ConfigService configService, Logger logger, ArenaManager arenas, ChestScanner scanner,
                           JoinFeedback joins, StatsService stats, Supplier<RankTitles> ranks, Supplier<KingdomRegistry> kingdoms,
                           Tasks tasks, MapVoteService votes, BuilderMode builders, PointsService points, CoinService coins,
                           CosmeticService cosmetics, SoundPalette sounds, SpecialItems specials,
                           QuestService quests, KingdomStatsService kingdomStats, Parties parties, HologramService holograms,
                           WeeklyTournamentService weekly, LevelService levels, DailyStreakService streaks,
                           BattlePassService pass, AchievementService achievements, BountyService bounties,
                           KingdomMasteryService mastery, CrateService crates, BoosterService boosters,
                           Supplier<CompletableFuture<Integer>> reloader) {
        this.herald = herald;
        this.logger = logger;
        this.arenas = arenas;
        this.reloader = reloader;
        this.support = new CommandSupport(herald, arenas);
        this.coins = coins;
        this.cosmetics = cosmetics;
        this.sounds = sounds;
        this.configService = configService;
        this.kingdoms = kingdoms;
        this.levels = levels;
        this.streaks = streaks;
        this.pass = pass;
        this.achievements = achievements;
        this.mastery = mastery;
        this.crates = crates;
        this.adminCommands = new AdminCommands(support, configService, scanner, points, coins, specials, holograms, weekly, crates, boosters);
        this.playerCommands = new PlayerCommands(support, joins, stats, ranks, kingdoms, tasks, votes, points, coins,
                cosmetics, sounds, quests, kingdomStats, weekly, configService, levels, streaks, pass, achievements,
                bounties, mastery, crates);
        this.partyCommands = new PartyCommands(support, parties, configService);
        this.builders = builders;
    }

    public void register(Commands commands) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("toernooi")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(this::help);

        root.then(Commands.literal("help").executes(this::help));
        root.then(Commands.literal("list").executes(this::list));
        root.then(Commands.literal("reload")
                .requires(CommandSupport.permission(Permissions.ADMIN))
                .executes(this::reload));
        playerCommands.attach(root);
        partyCommands.attach(root);
        adminCommands.attach(root);

        commands.register(root.build(), "Het Toernooi van de Kroon", List.of("hg"));

        LiteralArgumentBuilder<CommandSourceStack> builder = Commands.literal("buildermode")
                .requires(CommandSupport.permission(Permissions.BUILDER))
                .executes(context -> builderMode(context, null))
                .then(Commands.literal("aan").executes(context -> builderMode(context, true)))
                .then(Commands.literal("uit").executes(context -> builderMode(context, false)));
        commands.register(builder.build(), "Bouwen en breken aan- of uitzetten", List.of());

        // /arrowtrails (en aliassen)
        commands.register(Commands.literal("arrowtrails")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> {
                    support.player(context).ifPresent(player -> CosmeticCategoryMenu.open(CosmeticCategory.ARROW_TRAIL, cosmetics, coins, herald, sounds, player));
                    return Command.SINGLE_SUCCESS;
                }).build(), "Kies of koop een arrow trail", List.of("pijlspoor", "trails"));

        // /shop (en /winkel)
        commands.register(Commands.literal("shop")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> {
                    support.player(context).ifPresent(player -> LobbyShopMenu.open(cosmetics, coins, herald, sounds, player));
                    return Command.SINGLE_SUCCESS;
                }).build(), "Open de Lobby Winkel", List.of("winkel"));

        // /chatkleur (en /chatcolor)
        commands.register(Commands.literal("chatkleur")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> {
                    support.player(context).ifPresent(player -> CosmeticCategoryMenu.open(CosmeticCategory.CHAT_COLOR, cosmetics, coins, herald, sounds, player));
                    return Command.SINGLE_SUCCESS;
                }).build(), "Kies of koop een chatkleur", List.of("chatcolor"));

        // /prefix
        commands.register(Commands.literal("prefix")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> {
                    support.player(context).ifPresent(player -> CosmeticCategoryMenu.open(CosmeticCategory.PREFIX, cosmetics, coins, herald, sounds, player));
                    return Command.SINGLE_SUCCESS;
                }).build(), "Kies, koop of zet een optionele prefix uit", List.of());

        // /coins [speler]
        commands.register(Commands.literal("coins")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> playerCommands.showCoins(context, null))
                .then(Commands.argument("speler", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                        .executes(context -> playerCommands.showCoins(context, context.getArgument("speler", String.class))))
                .build(), "Bekijk jouw Coins", List.of("munten"));

        // /leaderboard [wins|kills|deaths|kisten|coins|punten]
        commands.register(playerCommands.buildTopCommand("leaderboard")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .build(), "Bekijk de ranglijsten", List.of("lb"));

        // /daily (/dagelijks)
        commands.register(Commands.literal("daily")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> {
                    support.player(context).ifPresent(p -> DailyStreakMenu.open(streaks, configService, herald, p));
                    return Command.SINGLE_SUCCESS;
                }).build(), "Claim je dagelijkse streak-beloning", List.of("dagelijks"));

        // /pas (/kroonpas, /battlepass)
        commands.register(Commands.literal("pas")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> {
                    support.player(context).ifPresent(p -> BattlePassMenu.open(pass, herald, p));
                    return Command.SINGLE_SUCCESS;
                }).build(), "Open de gratis Kroonpas", List.of("kroonpas", "battlepass"));

        // /level (/xp)
        commands.register(Commands.literal("level")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> {
                    support.player(context).ifPresent(levels::showInfo);
                    return Command.SINGLE_SUCCESS;
                }).build(), "Bekijk jouw level, XP en Prestige", List.of("xp"));

        // /prestige
        commands.register(Commands.literal("prestige")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> {
                    support.player(context).ifPresent(levels::prestige);
                    return Command.SINGLE_SUCCESS;
                }).build(), "Prestige op max level voor permanente Coin-bonus", List.of());

        // /prestaties (/achievements)
        commands.register(Commands.literal("prestaties")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> {
                    support.player(context).ifPresent(p -> AchievementMenu.open(achievements, herald, p));
                    return Command.SINGLE_SUCCESS;
                }).build(), "Bekijk alle prestaties", List.of("achievements"));

        // /mastery
        commands.register(Commands.literal("mastery")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> {
                    support.player(context).ifPresent(p -> KingdomMasteryMenu.open(mastery, kingdoms.get(), herald, p));
                    return Command.SINGLE_SUCCESS;
                }).build(), "Bekijk jouw Kingdom Mastery", List.of());

        // /premie <speler> <coins> (/bounty)
        commands.register(Commands.literal("premie")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .then(Commands.argument("speler", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                        .then(Commands.argument("coins", IntegerArgumentType.integer(1, 100_000))
                                .executes(playerCommands::placeBounty)))
                .build(), "Zet een premie op een vijand in jouw toernooi", List.of("bounty"));

        // /crate
        commands.register(Commands.literal("crate")
                .requires(CommandSupport.permission(Permissions.PLAY))
                .executes(context -> {
                    support.player(context).ifPresent(p -> CrateMenu.spin(crates, herald, p));
                    return Command.SINGLE_SUCCESS;
                }).build(), "Open een Lobby Mystery Crate met een sleutel", List.of());
    }

    /** Zonder argument wisselt de buildermode om. */
    private int builderMode(CommandContext<CommandSourceStack> context, Boolean on) {
        if (context.getSource().getSender() instanceof Player player) {
            builders.set(player, on != null ? on : !builders.active(player));
        } else {
            herald.send(context.getSource().getSender(), "general.player-only");
        }
        return Command.SINGLE_SUCCESS;
    }

    private int help(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        herald.sendList(sender, "help.player");
        if (Permissions.has(sender, Permissions.ADMIN)) {
            herald.sendList(sender, "help.admin");
        }
        return Command.SINGLE_SUCCESS;
    }

    private int list(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        boolean admin = Permissions.has(sender, Permissions.ADMIN);
        List<Arena> visible = arenas.arenas().stream().filter(arena -> admin || arena.enabled()).toList();
        if (visible.isEmpty()) {
            herald.send(sender, "list.empty");
            return Command.SINGLE_SUCCESS;
        }
        herald.sendPlain(sender, "list.header");
        for (Arena arena : visible) {
            herald.sendPlain(sender, "list.entry",
                    Placeholder.unparsed("arena", arena.name()),
                    Placeholder.component("state", herald.render(arenas.stateKey(arena))),
                    Placeholder.unparsed("count", String.valueOf(arenas.playerCount(arena))),
                    Placeholder.unparsed("max", String.valueOf(arena.maxPlayers())));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int reload(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        reloader.get().whenComplete((issues, error) -> {
            if (error != null) {
                logger.log(Level.SEVERE, "Herladen mislukt", error);
                herald.send(sender, "general.reload-failed");
            } else {
                herald.send(sender, "general.reloaded", Placeholder.unparsed("issues", String.valueOf(issues)));
            }
        });
        return Command.SINGLE_SUCCESS;
    }
}
