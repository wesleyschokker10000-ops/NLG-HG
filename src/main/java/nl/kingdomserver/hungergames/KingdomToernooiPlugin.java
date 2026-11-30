package nl.kingdomserver.hungergames;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.arena.ArenaRepository;
import nl.kingdomserver.hungergames.arena.ChestScanner;
import nl.kingdomserver.hungergames.arena.SetupVisualizer;
import nl.kingdomserver.hungergames.arena.TemplateWorldService;
import nl.kingdomserver.hungergames.command.JoinFeedback;
import nl.kingdomserver.hungergames.command.ToernooiCommand;
import nl.kingdomserver.hungergames.config.ConfigIssues;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.LocationsStore;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.cosmetic.CosmeticRegistry;
import nl.kingdomserver.hungergames.cosmetic.CosmeticService;
import nl.kingdomserver.hungergames.cosmetic.PrefixFormatter;
import nl.kingdomserver.hungergames.game.GameServices;
import nl.kingdomserver.hungergames.hologram.HologramService;
import nl.kingdomserver.hungergames.hook.LuckPermsHook;
import nl.kingdomserver.hungergames.hook.MoneyProvider;
import nl.kingdomserver.hungergames.hook.PlaceholderHook;
import nl.kingdomserver.hungergames.hook.VaultHook;
import nl.kingdomserver.hungergames.kingdom.KingdomRegistry;
import nl.kingdomserver.hungergames.kit.KitRegistry;
import nl.kingdomserver.hungergames.listener.ArrowTrailListener;
import nl.kingdomserver.hungergames.listener.BuilderMode;
import nl.kingdomserver.hungergames.listener.ChatListener;
import nl.kingdomserver.hungergames.listener.CommandWhitelistListener;
import nl.kingdomserver.hungergames.listener.CrateListener;
import nl.kingdomserver.hungergames.listener.GameplayListener;
import nl.kingdomserver.hungergames.listener.LobbyListener;
import nl.kingdomserver.hungergames.listener.MapVoteListener;
import nl.kingdomserver.hungergames.listener.MenuListener;
import nl.kingdomserver.hungergames.listener.ProtectionListener;
import nl.kingdomserver.hungergames.listener.RestrictionListener;
import nl.kingdomserver.hungergames.listener.SessionListener;
import nl.kingdomserver.hungergames.listener.SignListener;
import nl.kingdomserver.hungergames.listener.SpecialsListener;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.loot.LootService;
import nl.kingdomserver.hungergames.party.Parties;
import nl.kingdomserver.hungergames.player.PlayerStateService;
import nl.kingdomserver.hungergames.player.SnapshotStore;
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
import nl.kingdomserver.hungergames.stats.RewardService;
import nl.kingdomserver.hungergames.stats.StatsService;
import nl.kingdomserver.hungergames.storage.Database;
import nl.kingdomserver.hungergames.theme.EffectPalette;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.tournament.WeeklyTournamentService;
import nl.kingdomserver.hungergames.ui.HotbarItems;
import nl.kingdomserver.hungergames.ui.LobbyUi;
import nl.kingdomserver.hungergames.ui.SignService;
import nl.kingdomserver.hungergames.util.Tasks;
import nl.kingdomserver.hungergames.vote.MapVoteService;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * KingdomToernooi - Het Toernooi van de Kroon.
 * Deze klasse bouwt alleen de services op en verbindt ze; logica zit in de pakketten.
 */
public final class KingdomToernooiPlugin extends JavaPlugin {

    private Tasks tasks;
    private ConfigService configService;
    private Herald herald;
    private SoundPalette sounds;
    private EffectPalette effects;
    private LootService loot;
    private SpecialItems specials;
    private SignService signs;
    private Database database;
    private ArenaManager arenaManager;
    private BukkitTask visualizerTask;
    private BukkitTask voteTask;
    private BukkitTask specialsTask;
    private BukkitTask hologramTask;
    private BukkitTask lobbyUiTask;
    private BukkitTask arrowTrailTask;
    private BukkitTask weeklyTask;
    private HologramService holograms;
    private MapVoteService votes;
    private LobbyUi lobbyUi;
    private ArrowTrailListener arrowTrails;
    private volatile KingdomRegistry kingdoms;
    private volatile RankTitles ranks;
    private volatile KitRegistry kits = KitRegistry.EMPTY;
    private volatile CosmeticRegistry cosmeticsRegistry = CosmeticRegistry.EMPTY;
    private Optional<MoneyProvider> money = Optional.empty();

    @Override
    public void onEnable() {
        tasks = new Tasks(this);
        configService = new ConfigService(this, tasks);
        ConfigIssues issues = configService.loadInitial();
        PluginConfig config = configService.config();

        herald = new Herald(getLogger());
        sounds = new SoundPalette();
        effects = new EffectPalette(this);
        ItemFactory itemFactory = new ItemFactory(herald);
        loot = new LootService(itemFactory);
        HotbarItems items = new HotbarItems(this, herald, itemFactory);
        specials = new SpecialItems(this, herald, itemFactory, () -> configService.config().specials());
        itemFactory.specials(id -> SpecialItems.Type.byId(id)
                .filter(type -> type != SpecialItems.Type.KONINGSKANON)
                .map(specials::create));
        signs = new SignService(this, tasks, herald);
        signs.load();
        applyConfig(issues);

        LocationsStore locations = new LocationsStore(this, tasks);
        locations.load();

        database = Database.create(config.storage(), getDataFolder(), getLogger());
        database.migrate();
        PlayerStateService playerStates = new PlayerStateService(new SnapshotStore(database), tasks, getLogger());
        StatsService stats = new StatsService(database, getLogger());
        PointsService points = new PointsService(database, tasks, herald, getLogger());
        CoinService coins = new CoinService(database, tasks, herald, getLogger());
        CosmeticService cosmetics = new CosmeticService(database, tasks, coins, () -> cosmeticsRegistry, getLogger());
        BoosterService boosters = new BoosterService(configService, herald, sounds);
        LevelService levels = new LevelService(database, configService, coins, points, boosters, herald, sounds, getLogger());
        coins.rewardMultiplier(uuid -> boosters.coinMultiplier(uuid, levels.prestigeCoinFactor(uuid)));

        CrateService crates = new CrateService(this, database, tasks, configService, coins, points, boosters, cosmetics, herald, sounds, getLogger());
        crates.loadLocation();
        levels.keyGiver(crates::giveKeys);

        DailyStreakService streaks = new DailyStreakService(database, configService, coins, points, levels, boosters, herald, sounds, getLogger());
        streaks.keyGiver(crates::giveKeys);

        BattlePassService pass = new BattlePassService(database, configService, levels, coins, points, boosters, herald, sounds, getLogger());
        pass.keyGiver(crates::giveKeys);

        AchievementService achievements = new AchievementService(database, configService, coins, levels, herald, sounds, getLogger());
        BountyService bounties = new BountyService(configService, coins, herald, sounds);
        KingdomMasteryService mastery = new KingdomMasteryService(database, configService, coins, () -> kingdoms, herald, sounds, getLogger());
        mastery.loadWeekly();

        RewardService rewards = new RewardService(herald, getLogger(), this::money, points, coins);
        QuestService quests = new QuestService(database, configService, points, coins, levels, streaks, achievements, crates, herald, sounds, getLogger());
        KingdomStatsService kingdomStats = new KingdomStatsService(database, getLogger());
        kingdomStats.load();
        Parties parties = new Parties(System::currentTimeMillis);

        TemplateWorldService templates = new TemplateWorldService(this, tasks);
        templates.cleanupOrphans();
        arenaManager = new ArenaManager(new ArenaRepository(this, tasks), templates, locations, getLogger());

        PluginManager plugins = getServer().getPluginManager();
        LuckPermsHook luckPerms = plugins.isPluginEnabled("LuckPerms") ? LuckPermsHook.create(getLogger()) : null;
        PrefixFormatter prefixes = new PrefixFormatter(configService, herald, cosmetics, arenaManager, luckPerms);

        GameServices services = new GameServices(this, tasks, configService, herald, sounds, effects, playerStates,
                templates, locations, loot, stats, rewards, items, signs, () -> kingdoms, points, coins, cosmetics,
                prefixes, () -> kits, specials, quests, parties, kingdomStats, levels, bounties, mastery);
        arenaManager.start(services, issues);

        holograms = new HologramService(this, tasks, configService, herald, stats, points, coins, kingdomStats, mastery, () -> kingdoms);
        holograms.load();

        JoinFeedback joins = new JoinFeedback(arenaManager, herald, sounds);
        WeeklyTournamentService weekly = new WeeklyTournamentService(this, tasks, configService, arenaManager, joins, herald, sounds);
        weekly.load();

        BuilderMode builders = new BuilderMode(arenaManager, herald);
        SpecialsListener specialsListener = new SpecialsListener(arenaManager, specials, herald, this);
        votes = new MapVoteService(arenaManager, locations, configService, herald, sounds, items, builders::active, parties);
        votes.pausedWhen(weekly::isRegistrationOpen);

        lobbyUi = new LobbyUi(arenaManager, locations, configService, herald, stats, points, coins, cosmetics,
                prefixes, items, () -> ranks, builders::active, weekly::statusComponent);
        cosmetics.onVisualChange(lobbyUi::refreshPlayer);
        arrowTrails = new ArrowTrailListener(cosmetics);

        register(plugins,
                builders,
                new ChatListener(configService, prefixes),
                new LobbyListener(arenaManager, configService, lobbyUi, items, cosmetics, coins, herald, sounds),
                new CrateListener(crates, herald),
                arrowTrails,
                new MapVoteListener(votes, items, arenaManager, configService, tasks),
                new SessionListener(arenaManager, playerStates, locations, stats, herald, points, coins, cosmetics, quests,
                        parties, lobbyUi, levels, streaks, pass, achievements, mastery, crates),
                specialsListener,
                new GameplayListener(arenaManager, herald, effects, items),
                new RestrictionListener(arenaManager, items),
                new ProtectionListener(arenaManager, tasks),
                new CommandWhitelistListener(arenaManager, herald, sounds),
                new MenuListener(),
                new SignListener(arenaManager, signs, joins, herald, tasks));

        ToernooiCommand command = new ToernooiCommand(herald, configService, getLogger(), arenaManager, new ChestScanner(tasks),
                joins, stats, () -> ranks, () -> kingdoms, tasks, votes, builders, points, coins, cosmetics, sounds, specials,
                quests, kingdomStats, parties, holograms, weekly, levels, streaks, pass, achievements, bounties, mastery,
                crates, boosters, this::reloadAll);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> command.register(event.registrar()));

        if (plugins.isPluginEnabled("PlaceholderAPI")) {
            new PlaceholderHook(this, stats, arenaManager, herald, () -> ranks, points, coins, cosmetics, weekly,
                    levels, streaks, pass, boosters, crates, achievements).register();
            getLogger().info("PlaceholderAPI gevonden: %toernooi_...% placeholders zijn beschikbaar.");
        }

        visualizerTask = tasks.timer(new SetupVisualizer(arenaManager::arenas, effects, herald), 20L, 10L);
        voteTask = tasks.timer(votes, 40L, 20L);
        specialsTask = tasks.timer(specialsListener, 20L, 4L);
        hologramTask = tasks.timer(holograms, 60L, 20L);
        lobbyUiTask = tasks.timer(lobbyUi, 20L, 20L);
        arrowTrailTask = tasks.timer(arrowTrails, 2L, 2L);
        weeklyTask = tasks.timer(weekly, 40L, 20L);

        for (Player online : getServer().getOnlinePlayers()) {
            playerStates.recover(online, locations::lobby, player -> herald.send(player, "end.shutdown"));
            UUID uuid = online.getUniqueId();
            stats.load(uuid, online.getName());
            points.load(uuid);
            coins.load(uuid);
            cosmetics.load(uuid);
            quests.load(uuid);
            levels.load(uuid);
            streaks.load(uuid);
            pass.load(uuid);
            achievements.load(uuid);
            mastery.load(uuid);
            crates.load(uuid);
        }

        getLogger().info("Het Toernooi van de Kroon is gereed met " + arenaManager.arenas().size() + " toernooiveld(en)"
                + (issues.isEmpty() ? "." : " (" + issues.count() + " configuratiewaarschuwingen)."));
    }

    private void register(PluginManager plugins, Listener... listeners) {
        for (Listener listener : listeners) {
            plugins.registerEvents(listener, this);
        }
    }

    /** Past config, berichten en loot toe (bij opstarten en na /toernooi reload). */
    private void applyConfig(ConfigIssues issues) {
        PluginConfig config = configService.config();
        herald.update(configService.messages(), config.ui().serverIp());
        sounds.update(config.sounds(), issues);
        effects.update(config.effects(), issues);
        loot.compile(configService.loot(), issues);
        kingdoms = KingdomRegistry.build(config.kingdoms(), herald, getLogger());
        ranks = new RankTitles(config.ranks());
        kits = KitRegistry.build(config.kits(), herald, issues);
        cosmeticsRegistry = CosmeticRegistry.build(config.cosmetics(), herald, issues);
        signs.invalidate();
    }

    private CompletableFuture<Integer> reloadAll() {
        return configService.reloadAsync().thenCompose(issues -> {
            applyConfig(issues);
            return arenaManager.reloadArenas(issues).thenApply(skipped -> issues.count());
        });
    }

    private Optional<MoneyProvider> money() {
        if (money.isEmpty() && getServer().getPluginManager().isPluginEnabled("Vault")) {
            money = VaultHook.create(this);
        }
        return money;
    }

    @Override
    public void onDisable() {
        if (visualizerTask != null) {
            visualizerTask.cancel();
        }
        if (specialsTask != null) {
            specialsTask.cancel();
        }
        if (arrowTrailTask != null) {
            arrowTrailTask.cancel();
            arrowTrails.clear();
        }
        if (weeklyTask != null) {
            weeklyTask.cancel();
        }
        if (lobbyUiTask != null) {
            lobbyUiTask.cancel();
            lobbyUi.shutdown();
        }
        if (hologramTask != null) {
            hologramTask.cancel();
            holograms.shutdown();
        }
        if (voteTask != null) {
            voteTask.cancel();
            votes.shutdown();
        }
        if (arenaManager != null) {
            arenaManager.shutdown();
        }
        if (database != null) {
            database.close();
        }
        if (tasks != null) {
            tasks.shutdown();
        }
    }
}
