package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import nl.kingdomserver.hungergames.arena.Arena;
import nl.kingdomserver.hungergames.arena.ArenaPoint;
import nl.kingdomserver.hungergames.arena.BlockPos;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.cosmetic.CosmeticEffects;
import nl.kingdomserver.hungergames.kingdom.Kingdom;
import nl.kingdomserver.hungergames.kingdom.KingdomRegistry;
import nl.kingdomserver.hungergames.kingdom.KingdomSelection;
import nl.kingdomserver.hungergames.loot.LootTables;
import nl.kingdomserver.hungergames.player.FreezeEffect;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.theme.TimeFormat;
import nl.kingdomserver.hungergames.ui.HotbarItems;
import nl.kingdomserver.hungergames.ui.KingdomMenu;
import nl.kingdomserver.hungergames.ui.SpectatorMenu;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.stream.Collectors;

/**
 * Eén toernooiveld met zijn eigen fase, strijders, wereld en timers.
 * Alle methodes worden op de main thread aangeroepen.
 */
public final class Game {

    public enum JoinResult { PENDING, DISABLED, IN_PROGRESS, RESETTING, FULL, ALREADY_PLAYING }

    public enum LeaveReason {
        /** /toernooi leave of het bed-item. */
        COMMAND,
        /** Uitgelogd; telt als sneuvelen tijdens de strijd (combat-log). */
        QUIT,
        /** Door een andere plugin weggeteleporteerd uit de Wachtzaal. */
        TELEPORTED,
        /** Normaal einde van het toernooi. */
        END,
        /** Door de staf gestopt. */
        STOP
    }

    enum Cause { DIED, LEFT, EXPLODED }

    private static final long PREPARE_COOLDOWN_MILLIS = 30_000L;

    private final GameServices services;
    private final PlayerIndex index;
    private final Herald herald;
    private final StateMachine machine = new StateMachine();
    private final Map<GameState, GamePhase> phases = new EnumMap<>(GameState.class);
    private final Map<UUID, Tribute> tributes = new LinkedHashMap<>();
    private final Set<UUID> teleporting = new HashSet<>();
    private final Random random = new Random();
    private final EventSchedule schedule = new EventSchedule();
    private final BorderController border = new BorderController();
    private final StartingPhase starting;
    private final DeathmatchPhase deathmatch;
    private final EndingPhase ending;
    private final GameUi ui;
    private final RoundExtras extras = new RoundExtras(this);
    private final Airdrops airdrops = new Airdrops(this);
    private final StallWatch stall = new StallWatch(this);
    /** Party van elke strijder die met minstens één partygenoot meedoet (vast vanaf de start). */
    private final Map<UUID, String> roundParty = new HashMap<>();
    private final BukkitTask ticker;

    private Arena arena;
    private int pulses;
    private boolean disposed;

    private PluginConfig settings;
    private LootTables loot;
    private KingdomRegistry kingdoms;
    private KingdomSelection selection;
    private CombatTracker combat;
    private World world;
    private int worldGeneration;
    private boolean preparing;
    private long prepareCooldownUntil;
    private int elapsed;
    private int initialTributes;
    private boolean forced;
    private boolean stopped;
    private Kingdom empireKingdom;
    private int celebrationTick;
    private boolean weeklyTournament;
    private java.util.function.BiConsumer<Game, List<Tribute>> onWeeklyFinish;
    private boolean firstBloodClaimed;
    private final Set<BlockPos> feastChests = new HashSet<>();
    private final Map<UUID, Boolean> lastHitWasBow = new HashMap<>();

    public Game(GameServices services, Arena arena, PlayerIndex index) {
        this.services = services;
        this.arena = arena;
        this.index = index;
        this.herald = services.herald();
        this.starting = new StartingPhase(this);
        this.deathmatch = new DeathmatchPhase(this);
        this.ending = new EndingPhase(this);
        register(new WaitingPhase(this));
        register(starting);
        register(new PregamePhase(this));
        register(new GracePhase(this));
        register(new ActivePhase(this));
        register(deathmatch);
        register(ending);
        register(new ResettingPhase(this));
        this.ui = new GameUi(this);
        resetRound();
        this.ticker = services.tasks().timer(this::pulse, 5L, 5L);
    }

    private void register(GamePhase phase) {
        phases.put(phase.state(), phase);
    }

    // ------------------------------------------------------------------ toegang

    public Arena arena() {
        return arena;
    }

    public GameState state() {
        return machine.current();
    }

    public World world() {
        return world;
    }

    public PluginConfig settings() {
        return settings;
    }

    public KingdomRegistry kingdoms() {
        return kingdoms;
    }

    public KingdomSelection selection() {
        return selection;
    }

    public GameServices services() {
        return services;
    }

    Herald herald() {
        return herald;
    }

    GamePhase phase() {
        return phases.get(machine.current());
    }

    EventSchedule schedule() {
        return schedule;
    }

    BorderController border() {
        return border;
    }

    LootTables loot() {
        return loot;
    }

    Random random() {
        return random;
    }

    int elapsed() {
        return elapsed;
    }

    int initialTributes() {
        return initialTributes;
    }

    boolean forced() {
        return forced;
    }

    public Optional<Tribute> tribute(UUID uuid) {
        return Optional.ofNullable(tributes.get(uuid));
    }

    public Collection<Tribute> tributes() {
        return Collections.unmodifiableCollection(tributes.values());
    }

    /** Alle ingeschreven strijders, inclusief wie nog wordt ingeschreven. */
    public int participantCount() {
        return tributes.size();
    }

    public int aliveCount() {
        int count = 0;
        for (Tribute tribute : tributes.values()) {
            if (tribute.isAlive()) {
                count++;
            }
        }
        return count;
    }

    boolean isFull() {
        return tributes.size() >= arena.maxPlayers();
    }

    public List<Tribute> alive() {
        List<Tribute> alive = new ArrayList<>();
        for (Tribute tribute : tributes.values()) {
            if (tribute.isAlive()) {
                alive.add(tribute);
            }
        }
        return alive;
    }

    /** Alle online deelnemers (levend en gevallen). */
    public List<Player> onlinePlayers() {
        List<Player> players = new ArrayList<>();
        for (Tribute tribute : tributes.values()) {
            if (tribute.status() != Tribute.Status.JOINING) {
                Player player = tribute.player();
                if (player != null) {
                    players.add(player);
                }
            }
        }
        return players;
    }

    public boolean isIdle() {
        return state() == GameState.WAITING && tributes.isEmpty();
    }

    /**
     * Vervangt de arena-opzet en neemt de nieuwe instellingen over (na herladen).
     * Alleen als er niemand speelt; een al voorbereide speelwereld wordt weggegooid.
     */
    public boolean replaceArena(Arena updated) {
        if (!isIdle()) {
            return false;
        }
        worldGeneration++;
        preparing = false;
        if (world != null) {
            services.templates().disposeGameWorld(world, services.locations().lobby());
            world = null;
        }
        this.arena = updated;
        resetRound();
        return true;
    }

    public Optional<Kingdom> kingdomOf(UUID uuid) {
        return selection.kingdomOf(uuid).flatMap(this::kingdomById);
    }

    public Optional<Kingdom> kingdomById(String id) {
        if (id == null) {
            return Optional.empty();
        }
        if (empireKingdom != null && empireKingdom.id().equalsIgnoreCase(id)) {
            return Optional.of(empireKingdom);
        }
        return kingdoms.get(id);
    }

    public GameStyle style() {
        return state().isLobby() ? extras.previewStyle() : extras.style();
    }

    public void forceStyle(GameStyle style) {
        extras.forcedStyle(style);
        ui.markTeamsDirty();
    }

    public void refreshTeams() {
        ui.markTeamsDirty();
    }

    public boolean isWeeklyTournament() {
        return weeklyTournament;
    }

    public void markWeeklyTournament(GameStyle style, java.util.function.BiConsumer<Game, List<Tribute>> onFinish) {
        this.weeklyTournament = true;
        this.onWeeklyFinish = onFinish;
        extras.forcedStyle(style);
    }

    public void clearWeeklyTournament() {
        this.weeklyTournament = false;
        this.onWeeklyFinish = null;
        extras.forcedStyle(null);
    }

    public boolean isTeamKingdomMode() {
        if (!kingdoms.enabled()) {
            return false;
        }
        GameStyle active = extras.style();
        if (active == GameStyle.EMPIRE_VS_KINGDOM) {
            return true;
        }
        if (extras.isDuoMode()) {
            return true;
        }
        if (active == GameStyle.KINGDOM && settings.gameStyles().kingdom().teamMode()) {
            return true;
        }
        return kingdoms.rijkenstrijd();
    }

    public String teamModeKey() {
        return "options.team_mode." + extras.teamModeChoice();
    }

    /** Werkt live de maximumgrootte per kingdom bij in de Wachtzaal op basis van de Solo/Duo stemmen. */
    public void syncTeamModeCap() {
        if (selection == null || !state().isLobby()) {
            return;
        }
        GameStyle preview = style();
        if (preview == GameStyle.EMPIRE_VS_KINGDOM) {
            selection.maxPerKingdom(0);
        } else if (settings.options().enabled() && settings.options().teamMode()) {
            selection.maxPerKingdom(extras.isDuoMode() ? 2 : 1);
        } else {
            selection.maxPerKingdom(0);
        }
        refreshKingdomMenus();
    }

    int graceDuration() {
        if (extras.style() == GameStyle.MANIA) {
            return settings.gameStyles().mania().graceSeconds();
        }
        return settings.timers().grace();
    }

    /** "Henk van Jenava", of alleen de naam zonder rijk. */
    public Component displayName(Tribute tribute) {
        Optional<Kingdom> kingdom = kingdomOf(tribute.uuid());
        if (kingdom.isEmpty()) {
            return Component.text(tribute.name());
        }
        return herald.render("format.player-with-kingdom",
                Placeholder.unparsed("player", tribute.name()),
                Placeholder.component("kingdom", kingdom.get().name()));
    }

    public Component kingdomName(UUID uuid) {
        return kingdomOf(uuid).map(Kingdom::name).orElseGet(() -> herald.render("kingdom.none"));
    }

    public Optional<EventSchedule.Upcoming> upcoming() {
        return schedule.next(elapsed);
    }

    // ------------------------------------------------------------------ hartslag

    private void pulse() {
        pulses++;
        try {
            phase().effectTick(pulses * 5);
            if (state().isInGame()) {
                airdrops.pulse(pulses);
            }
            if (pulses % 4 == 0) {
                phase().tick();
                extras.tick();
                stall.tick();
                refreshUi();
                services.signs().update(arena.name(), herald.render(state().messageKey()), participantCount(), arena.maxPlayers());
            }
        } catch (RuntimeException ex) {
            services.plugin().getLogger().log(Level.SEVERE, "Fout in het toernooi van " + arena.name(), ex);
        }
    }

    void transition(GameState to) {
        phase().exit();
        machine.transition(to);
        phase().enter();
        ui.markTeamsDirty();
        refreshUi();
    }

    /** Werkt scoreboard, bossbar en tab bij. Een weergavefout mag de gameloop nooit onderbreken. */
    private void refreshUi() {
        try {
            ui.update();
        } catch (RuntimeException ex) {
            services.plugin().getLogger().log(Level.WARNING, "Weergave van " + arena.name() + " kon niet worden bijgewerkt", ex);
        }
    }

    void resetRound() {
        settings = services.config().config();
        loot = services.loot().current();
        kingdoms = services.kingdoms().get();
        selection = kingdoms.newSelection(arena.maxPlayers());
        combat = new CombatTracker(System::currentTimeMillis, settings.combatTagSeconds() * 1000L);
        schedule.clear();
        border.reset();
        elapsed = 0;
        initialTributes = 0;
        forced = false;
        stopped = false;
        empireKingdom = null;
        celebrationTick = 0;
        firstBloodClaimed = false;
        feastChests.clear();
        lastHitWasBow.clear();
        if (weeklyTournament) {
            weeklyTournament = false;
            onWeeklyFinish = null;
            extras.forcedStyle(null);
        }
        ui.reset();
        extras.reset();
        syncTeamModeCap();
        airdrops.reset();
        stall.reset();
        roundParty.clear();
    }

    // ------------------------------------------------------------------ in- en uitschrijven

    public JoinResult join(Player player) {
        if (!arena.enabled() || disposed) {
            return JoinResult.DISABLED;
        }
        if (state() == GameState.RESETTING) {
            return JoinResult.RESETTING;
        }
        if (!state().isLobby()) {
            return JoinResult.IN_PROGRESS;
        }
        if (isFull()) {
            return JoinResult.FULL;
        }
        if (arena.waitingRoom() == null) {
            services.plugin().getLogger().warning("De Wachtzaal van " + arena.name() + " ligt in een wereld die niet geladen is.");
            return JoinResult.DISABLED;
        }
        Tribute tribute = new Tribute(player);
        UUID uuid = player.getUniqueId();
        tributes.put(uuid, tribute);
        index.bind(uuid, this);
        services.states().capture(player).thenAccept(snapshot -> {
            boolean saved = snapshot != null;
            if (tributes.get(uuid) != tribute) {
                if (saved) {
                    services.states().discard(uuid, snapshot);
                }
                return;
            }
            if (!saved || !player.isOnline() || !state().isLobby() || disposed || arena.waitingRoom() == null) {
                tributes.remove(uuid);
                index.unbind(uuid, this);
                if (saved) {
                    services.states().discard(uuid, snapshot);
                }
                if (player.isOnline()) {
                    herald.send(player, saved ? "join.in-progress" : "join.saving-failed", Placeholder.unparsed("arena", arena.name()));
                }
                return;
            }
            completeJoin(player, tribute);
        });
        return JoinResult.PENDING;
    }

    private void completeJoin(Player player, Tribute tribute) {
        tribute.status(Tribute.Status.ALIVE);
        tribute.rememberDisplay(player);
        teleport(player, arena.waitingRoom());
        services.states().prepare(player, GameMode.ADVENTURE);
        giveLobbyItems(player);
        ui.attach(player, tribute);
        herald.broadcast(onlinePlayers(), "join.joined",
                Placeholder.unparsed("player", player.getName()),
                Placeholder.unparsed("count", String.valueOf(participantCount())),
                Placeholder.unparsed("max", String.valueOf(arena.maxPlayers())));
        services.sounds().play(player, SoundPalette.Cue.JOIN);
        herald.title(player, "join.welcome-title", "join.welcome-subtitle", Herald.LONG_TITLE);
        if (kingdoms.rijkenstrijd()) {
            herald.send(player, "kingdom.mode-rijkenstrijd");
        }
        refreshKingdomMenus();
    }

    private void giveLobbyItems(Player player) {
        HotbarItems items = services.items();
        if (kingdoms.enabled()) {
            player.getInventory().setItem(0, items.kingdomSelector());
        }
        if (extras.kits().enabled()) {
            player.getInventory().setItem(1, items.kitSelector());
        }
        if (!extras.categories().isEmpty()) {
            player.getInventory().setItem(2, items.optionVote());
        }
        if (services.quests().enabled()) {
            player.getInventory().setItem(3, items.questBook());
        }
        player.getInventory().setItem(8, items.leave());
    }

    public void leave(Player player, LeaveReason reason) {
        UUID uuid = player.getUniqueId();
        Tribute tribute = tributes.get(uuid);
        if (tribute == null) {
            return;
        }
        GameState state = state();
        if (tribute.status() == Tribute.Status.JOINING) {
            tributes.remove(uuid);
            index.unbind(uuid, this);
            return;
        }
        boolean flees = reason == LeaveReason.COMMAND || reason == LeaveReason.QUIT || reason == LeaveReason.TELEPORTED;
        if (state.isInGame() && tribute.isAlive() && flees) {
            eliminate(tribute, player, Cause.LEFT, true, false, false);
        }
        tributes.remove(uuid);
        index.unbind(uuid, this);
        if (state.isLobby()) {
            selection.remove(uuid);
        }
        teleporting.remove(uuid);
        lastHitWasBow.remove(uuid);
        services.bounties().clear(uuid);
        ui.detach(player, tribute);
        restoreVisibility(player);
        services.stats().record(uuid, tribute.name(), tribute.stats());
        extras.forget(uuid);
        RoundExtras.clearHealth(player);
        if (reason == LeaveReason.TELEPORTED) {
            services.states().restore(player, null, false);
        } else {
            services.states().restore(player, returnLocation(), true);
        }
        if (tribute.crowned() && settings.crown().enabled() && settings.crown().keepItem()) {
            for (ItemStack leftover : player.getInventory().addItem(services.items().crown(player.getName())).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
        if (reason == LeaveReason.COMMAND) {
            herald.send(player, "leave.you-left");
        }
        if (state.isLobby()) {
            herald.broadcast(onlinePlayers(), "leave.left",
                    Placeholder.unparsed("player", player.getName()),
                    Placeholder.unparsed("count", String.valueOf(participantCount())),
                    Placeholder.unparsed("max", String.valueOf(arena.maxPlayers())));
        }
        if (state.isInGame()) {
            checkVictory();
        }
        refreshKingdomMenus();
        ui.markTeamsDirty();
    }

    private Location returnLocation() {
        if (settings.returnTarget() == PluginConfig.ReturnTarget.LOBBY) {
            return index.spawn(settings.spawnWaitingRoom());
        }
        return null;
    }

    // ------------------------------------------------------------------ besturing door de staf

    public boolean forceStart() {
        if (aliveCount() < 1) {
            return false;
        }
        if (state() == GameState.WAITING) {
            forced = true;
            prepareCooldownUntil = 0;
            transition(GameState.STARTING);
            return true;
        }
        if (state() == GameState.STARTING) {
            forced = true;
            starting.forceShorten();
            return true;
        }
        return false;
    }

    public boolean stop() {
        GameState state = state();
        if (state == GameState.RESETTING || (state == GameState.WAITING && tributes.isEmpty())) {
            return false;
        }
        stopped = true;
        herald.broadcast(onlinePlayers(), "end.stopped");
        transition(GameState.RESETTING);
        return true;
    }

    /** Ruimt een leeg toernooi op (arena gesloten of herladen). */
    public void dispose() {
        disposed = true;
        ticker.cancel();
        worldGeneration++;
        if (world != null) {
            services.templates().disposeGameWorld(world, services.locations().lobby());
            world = null;
        }
    }

    /** Server stopt of plugin wordt uitgeschakeld: alles synchroon herstellen. */
    public void shutdown() {
        disposed = true;
        ticker.cancel();
        worldGeneration++;
        for (Tribute tribute : List.copyOf(tributes.values())) {
            index.unbind(tribute.uuid(), this);
            Player player = tribute.player();
            if (tribute.status() == Tribute.Status.JOINING) {
                services.states().discard(tribute.uuid());
                continue;
            }
            if (player == null) {
                continue;
            }
            ui.detach(player, tribute);
            restoreVisibility(player);
            services.stats().record(tribute.uuid(), tribute.name(), tribute.stats());
            RoundExtras.clearHealth(player);
            services.states().restore(player, returnLocation(), true);
            herald.send(player, "end.shutdown");
        }
        tributes.clear();
        if (world != null) {
            services.templates().unloadForShutdown(world);
            world = null;
        }
    }

    // ------------------------------------------------------------------ wereld voorbereiden

    boolean prepareCooldownActive() {
        return System.currentTimeMillis() < prepareCooldownUntil;
    }

    void prepareWorld() {
        if (world != null || preparing) {
            return;
        }
        preparing = true;
        int generation = ++worldGeneration;
        services.templates().createGameWorld(arena, settings.protection().fireSpread()).whenComplete((created, error) -> {
            if (error != null || created == null) {
                services.tasks().later(() -> onWorldPrepared(generation, null, error), 1L);
                return;
            }
            preload(created).whenComplete((ignored, preloadError) ->
                    services.tasks().later(() -> onWorldPrepared(generation, created, preloadError), 1L));
        });
    }

    private CompletableFuture<Void> preload(World target) {
        Set<Long> keys = new HashSet<>();
        for (BlockPos pos : arena.chests().keySet()) {
            keys.add(Chunk.getChunkKey(pos.x() >> 4, pos.z() >> 4));
        }
        List<ArenaPoint> points = new ArrayList<>(arena.spawns());
        points.addAll(arena.deathmatchSpawns());
        points.add(arena.center());
        for (ArenaPoint point : points) {
            keys.add(Chunk.getChunkKey((int) Math.floor(point.x()) >> 4, (int) Math.floor(point.z()) >> 4));
        }
        List<CompletableFuture<Chunk>> loads = new ArrayList<>();
        for (long key : keys) {
            loads.add(target.getChunkAtAsync((int) key, (int) (key >> 32)));
        }
        return CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new)).thenAcceptAsync(ignored -> {
            for (CompletableFuture<Chunk> load : loads) {
                load.join().addPluginChunkTicket(services.plugin());
            }
        }, services.tasks().main());
    }

    private void onWorldPrepared(int generation, World created, Throwable error) {
        if (generation != worldGeneration || disposed) {
            if (created != null) {
                services.templates().disposeGameWorld(created, services.locations().lobby());
            }
            return;
        }
        preparing = false;
        if (error != null || created == null) {
            if (created != null) {
                services.templates().disposeGameWorld(created, services.locations().lobby());
            }
            services.plugin().getLogger().log(Level.SEVERE, "Kon het toernooiveld " + arena.name() + " niet voorbereiden", error);
            herald.broadcast(onlinePlayers(), "countdown.prepare-failed");
            forced = false;
            prepareCooldownUntil = System.currentTimeMillis() + PREPARE_COOLDOWN_MILLIS;
            if (state() == GameState.STARTING) {
                transition(GameState.WAITING);
            }
            return;
        }
        world = created;
    }

    // ------------------------------------------------------------------ de ronde

    /** PREGAME: rijken vastleggen, strijders op de pedestals, kisten vullen. */
    void startRound() {
        for (Tribute tribute : List.copyOf(tributes.values())) {
            if (tribute.status() == Tribute.Status.JOINING) {
                tributes.remove(tribute.uuid());
                index.unbind(tribute.uuid(), this);
                Player player = tribute.player();
                if (player != null) {
                    herald.send(player, "pregame.removed-pending");
                }
            }
        }
        selection.lock();
        snapshotParties();
        extras.resolveOptions();
        assignKingdoms();
        world.setPVP(false);
        border.setup(world, arena.center(), arena.borderSize(), settings.border());
        extras.applyWorld(world);

        List<Tribute> order = spawnOrder();
        List<ArenaPoint> spawns = arena.spawns();
        for (int i = 0; i < order.size(); i++) {
            Tribute tribute = order.get(i);
            ArenaPoint spawn = spawns.get(i % spawns.size()).facing(arena.center());
            tribute.anchor(spawn);
            tribute.stats().addGame();
            Player player = tribute.player();
            if (player == null) {
                continue;
            }
            services.states().prepare(player, GameMode.SURVIVAL);
            extras.applyHealth(player);
            teleport(player, spawn.toLocation(world));
            FreezeEffect.apply(player);
            herald.send(player, "pregame.teleported");
        }
        loot.fillChests(world, arena.chests(), random);
        extras.afterFirstFill(world, arena.chests());
        extras.announceOptions(onlinePlayers());
        initialTributes = aliveCount();
        for (Tribute tribute : alive()) {
            selection.kingdomOf(tribute.uuid()).ifPresent(kingdom -> {
                services.kingdomStats().add(kingdom, 0, 0, 1);
                services.mastery().recordWeekly(kingdom, 0, 0, 1);
            });
        }
        ui.markTeamsDirty();
    }

    /** Legt vast wie met partygenoten meedoet; wie later de party verlaat, blijft deze ronde bondgenoot. */
    private void snapshotParties() {
        roundParty.clear();
        if (!settings.parties().enabled()) {
            return;
        }
        for (Tribute tribute : alive()) {
            services.parties().of(tribute.uuid()).ifPresent(party -> {
                boolean mateHere = services.parties().mates(tribute.uuid()).stream()
                        .anyMatch(mate -> tribute(mate).filter(Tribute::isAlive).isPresent());
                if (mateHere) {
                    roundParty.put(tribute.uuid(), party.id());
                }
            });
        }
    }

    /** Legt de kingdoms vast volgens de actieve gamestyle en Solo/Duo modus; iedereen krijgt eerlijk een kingdom. */
    private void assignKingdoms() {
        if (!kingdoms.enabled()) {
            return;
        }
        List<UUID> ids = alive().stream().map(Tribute::uuid).toList();
        if (extras.style() == GameStyle.EMPIRE_VS_KINGDOM) {
            selection.maxPerKingdom(0);
            assignEmpireVsKingdom(ids);
            return;
        }
        boolean teamModeVoting = settings.options().enabled() && settings.options().teamMode();
        if (teamModeVoting) {
            int cap = extras.isDuoMode() ? 2 : 1;
            selection.maxPerKingdom(cap);
            if (cap == 2) {
                alignPartyKingdoms();
            }
            selection.enforceMaxPerKingdom(ids, cap, random).forEach((uuid, kingdom) -> notifyKingdom(uuid, "kingdom.rebalanced"));
            selection.assignWithCap(ids, cap, random).forEach((uuid, kingdom) -> notifyKingdom(uuid, "kingdom.assigned"));
            if (cap == 2 && ids.size() >= 2) {
                selection.ensureRivalry(random).forEach((uuid, kingdom) -> notifyKingdom(uuid, "kingdom.moved"));
                selection.rebalance(ids, roundParty.keySet(), random).forEach((uuid, kingdom) -> notifyKingdom(uuid, "kingdom.rebalanced"));
            }
            return;
        }
        if (isTeamKingdomMode() || kingdoms.fairBalance()) {
            alignPartyKingdoms();
            selection.assignRemaining(ids, random).forEach((uuid, kingdom) -> notifyKingdom(uuid, "kingdom.assigned"));
            selection.ensureRivalry(random).forEach((uuid, kingdom) -> notifyKingdom(uuid, "kingdom.moved"));
            selection.rebalance(ids, roundParty.keySet(), random).forEach((uuid, kingdom) -> notifyKingdom(uuid, "kingdom.rebalanced"));
            return;
        }
        // Alleen als fair-balance en Solo/Duo beide expliciet uit staan
        alignPartyKingdomsSolo();
        selection.assignRandomRemaining(ids, random).forEach((uuid, kingdom) -> notifyKingdom(uuid, "kingdom.assigned"));
    }

    private void assignEmpireVsKingdom(List<UUID> ids) {
        PluginConfig.EmpireVsKingdomConfig evk = settings.gameStyles().empireVsKingdom();
        empireKingdom = kingdoms.get(evk.empireId()).orElseGet(() -> {
            TextColor empColor = KingdomRegistry.parseColor(evk.empireColor());
            if (empColor == null) {
                empColor = TextColor.color(0xFF5555);
            }
            Material empIcon = Material.matchMaterial(evk.empireIcon().toUpperCase(java.util.Locale.ROOT));
            if (empIcon == null || !empIcon.isItem()) {
                empIcon = Material.RED_BANNER;
            }
            Component empName = herald.parse(evk.empireName());
            Component empPrefix = evk.empirePrefix() != null && !evk.empirePrefix().isBlank()
                    ? herald.parse(evk.empirePrefix())
                    : herald.parse("<gray>[<dark_red>EMPIRE<gray>]");
            return new Kingdom(evk.empireId(), empName, empPrefix, empColor, empIcon,
                    KingdomRegistry.parseTrim(evk.empireTrim()), List.of());
        });
        List<Kingdom> candidates = kingdoms.all().stream()
                .filter(k -> !k.id().equalsIgnoreCase(empireKingdom.id()))
                .toList();
        if (candidates.isEmpty()) {
            return;
        }
        Kingdom opponent = candidates.get(random.nextInt(candidates.size()));
        Map<String, List<UUID>> partyGroups = new LinkedHashMap<>();
        roundParty.forEach((uuid, party) -> partyGroups.computeIfAbsent(party, k -> new ArrayList<>()).add(uuid));
        selection.assignTwoSides(ids, new ArrayList<>(partyGroups.values()), empireKingdom.id(), opponent.id(), random)
                .forEach((uuid, kingdom) -> notifyKingdom(uuid, "kingdom.assigned"));
        herald.broadcast(onlinePlayers(), "gamestyle.empire-vs-kingdom", Placeholder.component("kingdom", opponent.name()));
    }

    /** Solo-modus: als een partygenoot een kingdom koos (of krijgt), krijgt de hele party datzelfde kingdom. */
    private void alignPartyKingdomsSolo() {
        Map<String, List<UUID>> groups = new LinkedHashMap<>();
        roundParty.forEach((uuid, party) -> groups.computeIfAbsent(party, key -> new ArrayList<>()).add(uuid));
        for (List<UUID> members : groups.values()) {
            String kingdom = members.stream().map(selection::kingdomOf).flatMap(Optional::stream).findFirst().orElse(null);
            if (kingdom == null && !kingdoms.ids().isEmpty()) {
                kingdom = kingdoms.ids().get(random.nextInt(kingdoms.ids().size()));
            }
            if (kingdom == null) {
                continue;
            }
            for (UUID member : members) {
                if (!selection.kingdomOf(member).filter(kingdom::equals).isPresent()) {
                    selection.force(member, kingdom);
                    notifyKingdom(member, "kingdom.party-assigned");
                }
            }
        }
    }

    /** Rijkenstrijd: partygenoten komen in hetzelfde rijk. */
    private void alignPartyKingdoms() {
        Map<String, List<UUID>> groups = new LinkedHashMap<>();
        roundParty.forEach((uuid, party) -> groups.computeIfAbsent(party, key -> new ArrayList<>()).add(uuid));
        for (List<UUID> members : groups.values()) {
            String kingdom = members.stream().map(selection::kingdomOf).flatMap(Optional::stream).findFirst().orElse(null);
            if (kingdom == null) {
                kingdom = selection.assignRemaining(List.of(members.getFirst()), random).get(members.getFirst());
            }
            if (kingdom == null) {
                continue;
            }
            for (UUID member : members) {
                if (!selection.kingdomOf(member).filter(kingdom::equals).isPresent()) {
                    selection.force(member, kingdom);
                    notifyKingdom(member, "kingdom.party-assigned");
                }
            }
        }
    }

    private void notifyKingdom(UUID uuid, String key) {
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) {
            herald.send(player, key, Placeholder.component("kingdom", kingdomName(uuid)));
        }
    }

    /** Bondgenoten (rijk bij Rijkenstrijd, anders party) staan naast elkaar; de groepjes zelf staan willekeurig. */
    private List<Tribute> spawnOrder() {
        Map<String, List<Tribute>> groups = new LinkedHashMap<>();
        List<Tribute> shuffled = new ArrayList<>(alive());
        Collections.shuffle(shuffled, random);
        for (Tribute tribute : shuffled) {
            groups.computeIfAbsent(sideOf(tribute.uuid()).orElse("solo:" + tribute.uuid()), key -> new ArrayList<>()).add(tribute);
        }
        List<List<Tribute>> ordered = new ArrayList<>(groups.values());
        Collections.shuffle(ordered, random);
        List<Tribute> order = new ArrayList<>();
        ordered.forEach(order::addAll);
        return order;
    }

    /** De kant van een strijder: zijn rijk bij team-modus, anders zijn party (als bondgenoten aan staan). */
    private Optional<String> sideOf(UUID uuid) {
        if (isTeamKingdomMode()) {
            return selection.kingdomOf(uuid);
        }
        if (settings.parties().allies() && roundParty.containsKey(uuid)) {
            return Optional.of("party:" + roundParty.get(uuid));
        }
        return Optional.empty();
    }

    void pedestalEffects(int ticks) {
        Color fallback = Color.fromRGB(herald.primary().value());
        for (Tribute tribute : alive()) {
            if (tribute.anchor() != null) {
                Color color = kingdomOf(tribute.uuid()).map(Kingdom::bukkitColor).orElse(fallback);
                services.effects().pedestalRing(tribute.anchor().toLocation(world), color, ticks);
            }
        }
    }

    void unfreezeAll() {
        for (Tribute tribute : alive()) {
            Player player = tribute.player();
            if (player != null) {
                FreezeEffect.clear(player);
            }
        }
    }

    /** GRACE: de hoorn klinkt en het toernooi begint. */
    void beginFight() {
        elapsed = 0;
        for (Tribute tribute : alive()) {
            tribute.anchor(null);
        }
        buildSchedule();
        extras.giveKits();
        extras.applyStyleAtStart();
        List<Player> online = onlinePlayers();
        services.sounds().play(online, SoundPalette.Cue.ANNOUNCE);
        services.sounds().play(online, SoundPalette.Cue.START_BELL);
        herald.titleAll(online, "start.title", "start.subtitle", Herald.LONG_TITLE,
                Placeholder.unparsed("time", TimeFormat.spoken(graceDuration())));
        herald.broadcast(online, "start.broadcast");
        herald.broadcast(online, "gamestyle.announced", Placeholder.component("style", herald.render(extras.style().messageKey())));
        if (settings.broadcasts().startServerWide()) {
            herald.broadcast(outsiders(), "start.server-broadcast",
                    Placeholder.unparsed("arena", arena.name()),
                    Placeholder.unparsed("count", String.valueOf(aliveCount())));
        }
    }

    /** Tijd in de ronde, ingekort als er voor de snelle modus is gestemd. */
    private int scaled(int seconds) {
        return (int) Math.round(seconds * extras.tempo());
    }

    int maxGameTime() {
        return scaled(settings.timers().maxGameTime());
    }

    private void buildSchedule() {
        schedule.clear();
        for (int at : settings.timers().refills()) {
            schedule.add(scaled(at), "event.refill", this::refill);
        }
        PluginConfig.Feast feast = settings.feast();
        if (feast.enabled()) {
            int feastAt = scaled(feast.at());
            int announceAt = Math.max(0, feastAt - feast.announceBefore());
            schedule.add(announceAt, null, () -> announceFeast(feastAt - announceAt));
            for (int mark : new int[]{30, 10}) {
                if (feastAt - mark > announceAt) {
                    schedule.add(feastAt - mark, null, () -> announceFeast(mark));
                }
            }
            schedule.add(feastAt, "event.feast", this::spawnFeast);
        }
        if (settings.airdrops().enabled()) {
            for (int at : settings.airdrops().times()) {
                schedule.add(scaled(at), "event.airdrop", () -> {
                    if (isFightPhase()) {
                        airdrops.spawn();
                    }
                });
            }
        }
        if (settings.border().enabled()) {
            for (PluginConfig.BorderPhase phase : settings.border().phases()) {
                schedule.add(scaled(phase.at()), "event.border", () -> shrinkBorder(phase));
            }
        }
        schedule.add(maxGameTime(), "event.deathmatch", () -> {
            // het duel zelf wordt door ActivePhase gestart zodra deze tijd bereikt is
        });
    }

    void advanceClock() {
        elapsed++;
        schedule.tick(elapsed);
    }

    private void refill() {
        if (!isFightPhase()) {
            return;
        }
        loot.fillChests(world, arena.chests(), random);
        extras.afterRefill(world, arena.chests());
        List<Player> online = onlinePlayers();
        herald.broadcast(online, "refill.broadcast");
        services.sounds().play(online, SoundPalette.Cue.REFILL);
    }

    private void announceFeast(int secondsUntil) {
        if (!isFightPhase()) {
            return;
        }
        List<Player> online = onlinePlayers();
        herald.broadcast(online, "feast.announce", Placeholder.unparsed("time", TimeFormat.spoken(secondsUntil)));
        services.sounds().play(online, SoundPalette.Cue.FEAST);
    }

    private void spawnFeast() {
        if (!isFightPhase()) {
            return;
        }
        PluginConfig.Feast feast = settings.feast();
        String tier = loot.hasTier(feast.tier()) ? feast.tier() : "schatkamer";
        if (!loot.hasTier(tier)) {
            services.plugin().getLogger().warning("Loot-tier '" + feast.tier() + "' voor het gastmaal bestaat niet.");
        }
        ArenaPoint center = arena.center();
        for (int i = 0; i < feast.chests(); i++) {
            double angle = 2 * Math.PI * i / feast.chests();
            int x = (int) Math.floor(center.x() + Math.cos(angle) * feast.radius());
            int z = (int) Math.floor(center.z() + Math.sin(angle) * feast.radius());
            Block block = world.getBlockAt(x, surfaceY(x, (int) Math.floor(center.y()), z), z);
            block.setType(Material.CHEST, false);
            if (block.getState(false) instanceof Chest chest) {
                loot.fill(chest.getBlockInventory(), tier, random);
                feastChests.add(BlockPos.of(block));
            }
        }
        Location location = center.toLocation(world);
        services.effects().firework(location, null);
        List<Player> online = onlinePlayers();
        herald.broadcast(online, "feast.spawned");
        herald.titleAll(online, "feast.title", "feast.subtitle", Herald.LONG_TITLE);
        services.sounds().play(online, SoundPalette.Cue.FEAST);
    }

    private int surfaceY(int x, int startY, int z) {
        int y = startY;
        if (!world.getBlockAt(x, y, z).isPassable()) {
            for (int up = 1; up <= 6 && !world.getBlockAt(x, y, z).isPassable(); up++) {
                y = startY + up;
            }
            return y;
        }
        for (int down = 1; down <= 6 && world.getBlockAt(x, y - 1, z).isPassable(); down++) {
            y = startY - down;
        }
        return y;
    }

    private void shrinkBorder(PluginConfig.BorderPhase phase) {
        if (!isFightPhase()) {
            return;
        }
        int size = (int) Math.max(settings.deathmatch().borderSize(), Math.round(arena.borderSize() * phase.sizeFactor()));
        if (border.size() >= 0 && size >= border.size()) {
            return;
        }
        border.shrinkTo(size, phase.duration());
        List<Player> online = onlinePlayers();
        herald.broadcast(online, "border.shrink", Placeholder.unparsed("size", String.valueOf(size)));
        services.sounds().play(online, SoundPalette.Cue.BORDER);
    }

    private boolean isFightPhase() {
        return world != null && (state() == GameState.GRACE || state() == GameState.ACTIVE);
    }

    boolean shouldStartDeathmatch() {
        int alive = aliveCount();
        boolean fewLeft = alive <= settings.deathmatch().players() && alive < initialTributes;
        return fewLeft || elapsed >= maxGameTime();
    }

    void startDeathmatch() {
        deathmatch.byTime(elapsed >= maxGameTime());
        transition(GameState.DEATHMATCH);
    }

    /** DEATHMATCH: aankondiging, teleport naar de duelplekken, bevriezen. */
    void gatherForDeathmatch(boolean byTime) {
        schedule.clear();
        world.setPVP(false);
        List<Player> online = onlinePlayers();
        herald.broadcast(online, byTime ? "deathmatch.announce-time" : "deathmatch.announce",
                Placeholder.unparsed("count", String.valueOf(aliveCount())));
        services.sounds().play(online, SoundPalette.Cue.ANNOUNCE);
        herald.titleAll(online, "deathmatch.title", "deathmatch.subtitle", Herald.LONG_TITLE,
                Placeholder.unparsed("time", TimeFormat.spoken(settings.deathmatch().countdown())));

        List<ArenaPoint> spots = arena.deathmatchSpawns();
        List<Tribute> alive = alive();
        Collections.shuffle(alive, random);
        for (int i = 0; i < alive.size(); i++) {
            ArenaPoint base = spots.get(i % spots.size());
            int ring = i / spots.size();
            ArenaPoint point = ring == 0 ? base
                    : new ArenaPoint(base.x() + ring * 1.2, base.y(), base.z() + ring * 1.2, base.yaw(), base.pitch());
            point = point.facing(arena.center());
            Tribute tribute = alive.get(i);
            tribute.anchor(point);
            Player player = tribute.player();
            if (player != null) {
                teleport(player, point.toLocation(world));
                FreezeEffect.apply(player);
                services.quests().record(player, PluginConfig.QuestType.DEATHMATCH, 1, null);
            }
        }
        Location above = arena.center().toLocation(world).add(0, 8, 0);
        for (Tribute tribute : tributes.values()) {
            Player player = tribute.player();
            if (tribute.isFallen() && player != null) {
                teleport(player, above);
            }
        }
        border.center(arena.center());
        int current = border.size();
        int target = settings.deathmatch().borderSize();
        if (current < 0 || target < current) {
            border.shrinkTo(target, 0);
        }
    }

    /** Het duel begint echt. */
    void releaseForDuel() {
        for (Tribute tribute : alive()) {
            tribute.anchor(null);
        }
        unfreezeAll();
        world.setPVP(true);
        List<Player> online = onlinePlayers();
        services.sounds().play(online, SoundPalette.Cue.START_BELL);
        herald.titleAll(online, "deathmatch.fight-title", "deathmatch.fight-subtitle", Herald.SHORT_TITLE);
        herald.broadcast(online, "deathmatch.fight");
    }

    void beginOvertime() {
        List<Player> online = onlinePlayers();
        herald.broadcast(online, "deathmatch.overtime");
        services.sounds().play(online, SoundPalette.Cue.BORDER);
        border.shrinkTo(settings.deathmatch().finalSize(), settings.deathmatch().shrinkTime());
    }

    void overtimeDamage() {
        for (Tribute tribute : alive()) {
            Player player = tribute.player();
            if (player != null && state() == GameState.DEATHMATCH) {
                player.damage(settings.deathmatch().overtimeDamage());
            }
        }
    }

    void openPvp() {
        world.setPVP(true);
        List<Player> online = onlinePlayers();
        herald.broadcast(online, "grace.ended");
        herald.titleAll(online, "grace.ended-title", "grace.ended-subtitle", Herald.LONG_TITLE);
        services.sounds().play(online, SoundPalette.Cue.ANNOUNCE);
    }

    // ------------------------------------------------------------------ overwinning en kroning

    void checkVictory() {
        if (!state().isInGame()) {
            return;
        }
        boolean teams = isTeamKingdomMode() || (settings.parties().allies() && !roundParty.isEmpty());
        Map<UUID, String> alive = new LinkedHashMap<>();
        for (Tribute tribute : alive()) {
            alive.put(tribute.uuid(), teams ? sideOf(tribute.uuid()).orElse(null) : null);
        }
        // Testmodus: een geforceerd toernooi met één strijder eindigt pas als die strijder valt.
        if (initialTributes < 2 && !alive.isEmpty()) {
            return;
        }
        WinCondition.Outcome outcome = WinCondition.evaluate(alive, teams);
        if (outcome.decided()) {
            ending.outcome(outcome);
            transition(GameState.ENDING);
        }
    }

    /** ENDING: de Kampioen wordt gekroond. */
    void crown(WinCondition.Outcome outcome) {
        if (world != null) {
            world.setPVP(false);
        }
        for (Tribute tribute : alive()) {
            tribute.stats().survived(elapsed);
        }
        unfreezeAll();
        List<Player> online = onlinePlayers();
        List<Tribute> weeklyWinners = List.of();
        if (outcome.kind() != WinCondition.Kind.WINNER) {
            herald.broadcast(online, "end.no-winner");
            herald.titleAll(online, "end.no-winner-title", "end.no-winner-subtitle", Herald.LONG_TITLE);
        } else {
            List<Tribute> winners = outcome.winners().stream().map(tributes::get).filter(java.util.Objects::nonNull).toList();
            String names = winners.stream().map(Tribute::name).collect(Collectors.joining(", "));
            List<Tribute> credited = new ArrayList<>(winners);
            Optional<Kingdom> kingdom = outcome.kingdomId() == null ? Optional.empty() : kingdomById(outcome.kingdomId());
            for (Tribute tribute : tributes.values()) {
                if (credited.contains(tribute) || outcome.kingdomId() == null) {
                    continue;
                }
                // gevallen bondgenoten van het winnende rijk of de winnende party winnen mee
                if (sideOf(tribute.uuid()).filter(outcome.kingdomId()::equals).isPresent()) {
                    credited.add(tribute);
                }
            }
            weeklyWinners = List.copyOf(credited);
            Set<String> winningKingdoms = new HashSet<>();
            for (Tribute winner : winners) {
                selection.kingdomOf(winner.uuid()).ifPresent(winningKingdoms::add);
            }
            winningKingdoms.forEach(id -> {
                services.kingdomStats().add(id, 1, 0, 0);
                services.mastery().recordWeekly(id, 1, 0, 0);
            });
            PluginConfig.LevelConfig lvCfg = settings.progression().levels();
            PluginConfig.KingdomMasteryConfig masteryCfg = settings.progression().kingdomMastery();
            for (Tribute tribute : credited) {
                tribute.stats().addWin();
                Player player = tribute.player();
                if (player != null) {
                    services.rewards().give(player, settings.rewards().win());
                    services.levels().addXp(player, lvCfg.xpWin());
                    if (weeklyTournament) {
                        services.rewards().give(player, settings.weeklyTournament().winReward());
                        herald.send(player, "weekly.bonus-reward");
                    }
                    String own = selection.kingdomOf(tribute.uuid()).orElse(null);
                    services.quests().record(player, PluginConfig.QuestType.WINS, 1, own);
                    services.quests().record(player, PluginConfig.QuestType.TOP_3, 1, own);
                    services.quests().record(player, PluginConfig.QuestType.GAMESTYLE_WIN, 1, own);
                    services.quests().record(player, PluginConfig.QuestType.KINGDOM_WIN, 1, own);
                    if (roundParty.containsKey(tribute.uuid())) {
                        services.quests().record(player, PluginConfig.QuestType.PARTY_WIN, 1, own);
                    }
                    if (own != null) {
                        services.mastery().recordPersonal(player, own, masteryCfg.xpWin(), 1, 0);
                    }
                }
            }
            for (Tribute winner : winners) {
                winner.crowned(true);
                Player player = winner.player();
                if (player == null) {
                    continue;
                }
                herald.title(player, "end.crown-title", "end.crown-subtitle", Herald.LONG_TITLE);
                services.sounds().play(player, SoundPalette.Cue.CROWN);
                if (settings.crown().enabled()) {
                    player.getInventory().setHelmet(services.items().crown(player.getName()));
                }
            }
            for (Player player : online) {
                if (outcome.winners().contains(player.getUniqueId())) {
                    continue;
                }
                herald.title(player, "end.loser-title", "end.loser-subtitle", Herald.LONG_TITLE, Placeholder.unparsed("player", names));
            }
            TagResolver tags = TagResolver.resolver(
                    Placeholder.unparsed("player", names),
                    Placeholder.unparsed("players", names),
                    Placeholder.component("kingdom", kingdom.map(Kingdom::name).orElse(Component.empty())));
            String key = kingdom.isPresent() ? "end.winner-kingdom" : "end.winner";
            herald.broadcast(online, key, tags);
            if (settings.broadcasts().winServerWide()) {
                herald.broadcast(outsiders(), key + "-server", tags);
            }
        }
        PluginConfig.LevelConfig lvEnd = settings.progression().levels();
        PluginConfig.KingdomMasteryConfig masteryEnd = settings.progression().kingdomMastery();
        int survivedMinutes = elapsed / 60;
        for (Tribute tribute : tributes.values()) {
            services.bounties().clear(tribute.uuid());
            Player player = tribute.player();
            if (player != null && tribute.status() != Tribute.Status.JOINING) {
                services.rewards().give(player, settings.rewards().participation());
                services.levels().addXp(player, lvEnd.xpGame());
                if (weeklyTournament) {
                    services.rewards().give(player, settings.weeklyTournament().participationReward());
                }
                services.quests().record(player, PluginConfig.QuestType.GAMES, 1, null);
                services.quests().record(player, PluginConfig.QuestType.GAMESTYLE_PLAY, 1, null);
                if (roundParty.containsKey(tribute.uuid())) {
                    services.quests().record(player, PluginConfig.QuestType.PARTY_PLAY, 1, null);
                }
                if (tribute.isAlive() && survivedMinutes > 0) {
                    services.quests().record(player, PluginConfig.QuestType.SURVIVE_MINUTES, survivedMinutes, null);
                }
                selection.kingdomOf(tribute.uuid()).ifPresent(k -> services.mastery().recordPersonal(player, k, masteryEnd.xpGame(), 0, 1));
            }
        }
        if (weeklyTournament && onWeeklyFinish != null) {
            onWeeklyFinish.accept(this, weeklyWinners);
        }
        herald.broadcast(online, "end.returning", Placeholder.unparsed("time", TimeFormat.spoken(settings.timers().ending())));
    }

    void celebrate(WinCondition.Outcome outcome) {
        celebrationTick++;
        List<Color> colors = kingdomById(outcome.kingdomId())
                .map(kingdom -> List.of(kingdom.bukkitColor(), Color.fromRGB(herald.primary().value())))
                .orElse(null);
        for (UUID uuid : outcome.winners()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && tributes.containsKey(uuid)) {
                services.effects().firework(player.getLocation(), colors);
                CosmeticEffects.playWinEffect(services.cosmetics(), player, celebrationTick);
            }
        }
    }

    /** Iedereen op de server behalve de deelnemers van dit toernooi (plus de console). */
    private List<Audience> outsiders() {
        List<Audience> audiences = new ArrayList<>();
        audiences.add(Bukkit.getConsoleSender());
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!tributes.containsKey(player.getUniqueId())) {
                audiences.add(player);
            }
        }
        return audiences;
    }

    /** RESETTING: iedereen terug, speelwereld weg, daarna weer WAITING. */
    void tearDown() {
        LeaveReason reason = stopped ? LeaveReason.STOP : LeaveReason.END;
        for (Tribute tribute : List.copyOf(tributes.values())) {
            Player player = tribute.player();
            if (player != null) {
                leave(player, reason);
            } else {
                tributes.remove(tribute.uuid());
                index.unbind(tribute.uuid(), this);
            }
        }
        worldGeneration++;
        preparing = false;
        World old = world;
        world = null;
        CompletableFuture<Void> disposal = old == null ? CompletableFuture.completedFuture(null)
                : services.templates().disposeGameWorld(old, services.locations().lobby());
        disposal.whenComplete((ignored, error) -> {
            if (error != null) {
                services.plugin().getLogger().log(Level.WARNING, "Opruimen van de speelwereld van " + arena.name() + " mislukte", error);
            }
            services.tasks().later(() -> {
                if (!disposed && state() == GameState.RESETTING) {
                    resetRound();
                    transition(GameState.WAITING);
                }
            }, 1L);
        });
    }

    // ------------------------------------------------------------------ dood en toeschouwers

    public boolean pvpActive() {
        return state() == GameState.ACTIVE || (state() == GameState.DEATHMATCH && deathmatch.fighting());
    }

    /** Kan deze strijder nu geen schade oplopen? */
    public boolean invulnerable(Tribute tribute) {
        if (!tribute.isAlive()) {
            return true;
        }
        return switch (state()) {
            case GRACE, ACTIVE -> false;
            case DEATHMATCH -> !deathmatch.fighting();
            default -> true;
        };
    }

    /** Bondgenoten: hetzelfde rijk in Rijkenstrijd, of dezelfde party als bondgenoten aan staan. */
    public boolean sameTeam(Tribute a, Tribute b) {
        if (a == b) {
            return false;
        }
        Optional<String> side = sideOf(a.uuid());
        return side.isPresent() && side.equals(sideOf(b.uuid()));
    }

    public void recordHit(Tribute victim, Tribute attacker) {
        recordHit(victim, attacker, false, 0.0);
    }

    public void recordHit(Tribute victim, Tribute attacker, boolean bow, double finalDamage) {
        combat.hit(victim.uuid(), attacker.uuid());
        lastHitWasBow.put(victim.uuid(), bow);
        int dmg = (int) Math.round(finalDamage);
        if (dmg > 0) {
            Player attackerPlayer = attacker.player();
            if (attackerPlayer != null) {
                services.quests().record(attackerPlayer, PluginConfig.QuestType.DAMAGE_DEALT, dmg, null);
            }
        }
    }

    /** Dodelijke schade: de strijder valt, zijn loot valt op de grond. */
    public void lethalDamage(Player player) {
        Tribute tribute = tributes.get(player.getUniqueId());
        if (tribute != null) {
            eliminate(tribute, player, Cause.DIED, true, true, true);
        }
    }

    /** Vangnet als een strijder toch echt sterft (bijvoorbeeld door /kill). */
    public void handleDeath(Player player, PlayerDeathEvent event) {
        Tribute tribute = tributes.get(player.getUniqueId());
        if (tribute == null) {
            return;
        }
        event.deathMessage(null);
        if (!tribute.isAlive() || !state().isInGame()) {
            event.setKeepInventory(true);
            event.getDrops().clear();
            event.setKeepLevel(true);
            event.setDroppedExp(0);
            tribute.pendingSpectator(tribute.isFallen());
            return;
        }
        event.setKeepInventory(false);
        event.setKeepLevel(false);
        tribute.pendingSpectator(true);
        eliminate(tribute, player, Cause.DIED, false, false, true);
    }

    public Location respawnLocation(Player player) {
        Tribute tribute = tributes.get(player.getUniqueId());
        if (tribute == null) {
            return null;
        }
        if (state().isLobby()) {
            return arena.waitingRoom();
        }
        return world == null ? null : arena.center().toLocation(world).add(0, 3, 0);
    }

    public void handleRespawn(Player player) {
        Tribute tribute = tributes.get(player.getUniqueId());
        if (tribute == null || !tribute.pendingSpectator()) {
            return;
        }
        services.tasks().later(() -> {
            if (player.isOnline() && tributes.get(player.getUniqueId()) == tribute && tribute.pendingSpectator()) {
                tribute.pendingSpectator(false);
                makeSpectator(player, tribute);
            }
        }, 1L);
    }

    private void eliminate(Tribute tribute, Player player, Cause cause, boolean dropItems, boolean becomeSpectator,
                           boolean checkWin) {
        if (!tribute.isAlive() || !state().isInGame()) {
            return;
        }
        tribute.status(Tribute.Status.FALLEN);
        tribute.anchor(null);
        tribute.stats().addDeath();
        tribute.stats().survived(elapsed);
        Tribute killer = combat.lastAttacker(tribute.uuid()).map(tributes::get).filter(other -> other != tribute).orElse(null);
        combat.clear(tribute.uuid());
        Location location = player == null ? null : player.getLocation();
        if (player != null && dropItems) {
            dropInventory(player);
        }
        Component victimName = displayName(tribute);
        boolean wasBowKill = Boolean.TRUE.equals(lastHitWasBow.remove(tribute.uuid()));
        int remaining = aliveCount();
        if (player != null) {
            int mins = elapsed / 60;
            if (mins > 0) {
                services.quests().record(player, PluginConfig.QuestType.SURVIVE_MINUTES, mins, null);
            }
            // Geëindigd als 2e of 3e -> Top 3!
            if (remaining <= 2 && initialTributes >= 3) {
                services.quests().record(player, PluginConfig.QuestType.TOP_3, 1, null);
                services.levels().addXp(player, settings.progression().levels().xpTop3());
            }
        }
        Player killerPlayer = null;
        if (killer != null) {
            killer.addKill();
            killerPlayer = killer.player();
            if (killerPlayer != null) {
                herald.actionBar(killerPlayer, "death.kill-actionbar", Placeholder.component("victim", victimName));
                services.rewards().give(killerPlayer, settings.rewards().kill());
                services.levels().addXp(killerPlayer, settings.progression().levels().xpKill());
                extras.onKill(killerPlayer);
                CosmeticEffects.playKillEffect(services.cosmetics(), killerPlayer, location);
                services.quests().record(killerPlayer, PluginConfig.QuestType.KILLS, 1, null);
                services.quests().record(killerPlayer, PluginConfig.QuestType.KILL_STREAK, killer.kills(), null);
                if (wasBowKill) {
                    services.quests().record(killerPlayer, PluginConfig.QuestType.BOW_KILLS, 1, null);
                }
                if (killerPlayer.getHealth() <= 6.0) {
                    services.quests().record(killerPlayer, PluginConfig.QuestType.CLUTCH_KILL, 1, null);
                }
                if (!firstBloodClaimed) {
                    firstBloodClaimed = true;
                    herald.broadcast(onlinePlayers(), "first-blood",
                            Placeholder.component("killer", displayName(killer)),
                            Placeholder.component("victim", victimName));
                    services.quests().record(killerPlayer, PluginConfig.QuestType.FIRST_BLOOD, 1, null);
                    services.levels().addXp(killerPlayer, settings.progression().levels().xpFirstBlood());
                }
            }
            Player kp = killerPlayer;
            selection.kingdomOf(killer.uuid()).ifPresent(kingdom -> {
                services.kingdomStats().add(kingdom, 0, 1, 0);
                services.mastery().recordWeekly(kingdom, 0, 1, 0);
                if (kp != null) {
                    services.mastery().recordPersonal(kp, kingdom, settings.progression().kingdomMastery().xpKill(), 0, 0);
                }
            });
            boolean claimedBounty = services.bounties().claimOnKill(this, tribute, killer);
            if (claimedBounty && killerPlayer != null) {
                services.quests().record(killerPlayer, PluginConfig.QuestType.SHUTDOWN, 1, null);
            }
            services.bounties().onKillStreak(this, killer, killer.kills());
            killStreak(killer, killerPlayer, tribute);
        } else {
            services.bounties().clear(tribute.uuid());
        }
        String key = switch (cause) {
            case LEFT -> "death.left";
            case EXPLODED -> "pregame.exploded";
            case DIED -> killer != null ? "death.killed" : "death.died";
        };
        List<Player> online = onlinePlayers();
        TagResolver count = Placeholder.unparsed("count", String.valueOf(remaining));
        TagResolver[] deathTags = new TagResolver[]{
                Placeholder.component("victim", victimName),
                Placeholder.component("killer", killer == null ? Component.empty() : displayName(killer)),
                Placeholder.unparsed("player", tribute.name()),
                count,
                Placeholder.component("remaining", herald.render(remaining == 1 ? "death.remaining-one" : "death.remaining-many", count))
        };
        String customKillMsg = (cause == Cause.DIED && killerPlayer != null)
                ? CosmeticEffects.killMessageTemplate(services.cosmetics(), killerPlayer) : null;
        if (customKillMsg != null) {
            Component rendered = herald.parse(customKillMsg, deathTags);
            for (Player recipient : online) {
                recipient.sendMessage(rendered);
            }
        } else {
            herald.broadcast(online, key, deathTags);
        }
        services.sounds().play(online, SoundPalette.Cue.CANNON);
        if (location != null) {
            services.effects().lightning(location);
        }
        if (player != null && becomeSpectator) {
            makeSpectator(player, tribute);
        }
        ui.markTeamsDirty();
        if (checkWin) {
            checkVictory();
        }
    }

    /** Meldingen en bonuspunten voor kill-reeksen, en voor wie een reeks beëindigt. */
    private void killStreak(Tribute killer, Player killerPlayer, Tribute victim) {
        PluginConfig.KillStreaks streaks = settings.killStreaks();
        if (!streaks.enabled()) {
            return;
        }
        List<Player> online = onlinePlayers();
        if (victim.kills() >= streaks.shutdownFrom()) {
            herald.broadcast(online, "streak.ended",
                    Placeholder.component("player", displayName(killer)),
                    Placeholder.component("victim", displayName(victim)),
                    Placeholder.unparsed("count", String.valueOf(victim.kills())));
            if (killerPlayer != null && streaks.shutdownPoints() > 0) {
                services.points().add(killerPlayer, streaks.shutdownPoints());
            }
        }
        int kills = killer.kills();
        if (killerPlayer != null && kills >= streaks.bonusFrom() && streaks.bonusPoints() > 0) {
            services.points().add(killerPlayer, streaks.bonusPoints());
        }
        if (!streaks.announceAt().contains(kills)) {
            return;
        }
        TagResolver tags = TagResolver.resolver(Placeholder.component("player", displayName(killer)),
                Placeholder.unparsed("count", String.valueOf(kills)), Placeholder.unparsed("arena", arena.name()));
        herald.broadcast(online, "streak.reached", tags);
        services.sounds().play(online, SoundPalette.Cue.ANNOUNCE);
        if (kills >= streaks.serverWideFrom()) {
            herald.broadcast(outsiders(), "streak.reached-server", tags);
        }
        if (killerPlayer != null) {
            herald.title(killerPlayer, "streak.title", "streak.subtitle", Herald.SHORT_TITLE, tags);
        }
    }

    private void dropInventory(Player player) {
        Location location = player.getLocation();
        World target = location.getWorld();
        HotbarItems items = services.items();
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && !item.isEmpty() && items.type(item).isEmpty()) {
                target.dropItemNaturally(location, item);
            }
        }
        player.getInventory().clear();
        int experience = player.getTotalExperience();
        if (experience > 0) {
            target.spawn(location, ExperienceOrb.class, orb -> orb.setExperience(experience));
        }
        player.setTotalExperience(0);
        player.setLevel(0);
        player.setExp(0f);
    }

    private void makeSpectator(Player player, Tribute tribute) {
        boolean vanilla = settings.spectator().mode() == PluginConfig.SpectatorMode.SPECTATOR;
        Location location = player.getLocation();
        if (world == null || !location.getWorld().equals(world) || location.getY() < world.getMinHeight() + 2) {
            location = arena.center().toLocation(world != null ? world : location.getWorld()).add(0, 5, 0);
        } else {
            location = location.add(0, 1.5, 0);
        }
        services.states().prepare(player, vanilla ? GameMode.SPECTATOR : GameMode.ADVENTURE);
        if (!vanilla) {
            player.setAllowFlight(true);
            player.setFlying(true);
            player.setInvisible(true);
            player.setCollidable(false);
            player.getInventory().setItem(0, services.items().spectatorCompass());
            player.getInventory().setItem(8, services.items().leave());
        }
        teleport(player, location);
        hideSpectator(player);
        herald.title(player, "death.title", "death.subtitle", Herald.LONG_TITLE);
        herald.send(player, vanilla ? "death.spectator-info-vanilla" : "death.spectator-info");
        ui.markTeamsDirty();
    }

    private void hideSpectator(Player spectator) {
        boolean hide = settings.spectator().mode() == PluginConfig.SpectatorMode.FLY
                || settings.spectator().tab() == PluginConfig.TabStyle.HIDDEN;
        if (!hide) {
            return;
        }
        for (Tribute tribute : alive()) {
            Player viewer = tribute.player();
            if (viewer != null) {
                viewer.hidePlayer(services.plugin(), spectator);
            }
        }
    }

    private void restoreVisibility(Player player) {
        for (Player other : Bukkit.getOnlinePlayers()) {
            other.showPlayer(services.plugin(), player);
            player.showPlayer(services.plugin(), other);
        }
    }

    public boolean spectate(Player viewer, UUID target) {
        Tribute spectator = tributes.get(viewer.getUniqueId());
        Tribute followed = tributes.get(target);
        Player targetPlayer = Bukkit.getPlayer(target);
        if (spectator == null || !spectator.isFallen() || followed == null || !followed.isAlive() || targetPlayer == null) {
            return false;
        }
        teleport(viewer, targetPlayer.getLocation());
        herald.send(viewer, "spectator.teleported", Placeholder.unparsed("player", followed.name()));
        return true;
    }

    // ------------------------------------------------------------------ beweging, teleport, kisten

    public void teleport(Player player, Location location) {
        UUID uuid = player.getUniqueId();
        teleporting.add(uuid);
        try {
            player.teleport(location);
        } finally {
            teleporting.remove(uuid);
        }
    }

    public boolean isTeleportAllowed(UUID uuid) {
        return teleporting.contains(uuid);
    }

    /** Plek om naartoe te zetten bij vallen in de leegte terwijl de strijder beschermd is. */
    public Location safeSpot(Tribute tribute) {
        if (state().isLobby() || world == null) {
            return arena.waitingRoom();
        }
        if (tribute.anchor() != null) {
            return tribute.anchor().toLocation(world);
        }
        return arena.center().toLocation(world).add(0, 5, 0);
    }

    /**
     * Bewaakt de Wachtzaal en de pedestals.
     *
     * @return de plek waar de speler naartoe gezet moet worden, of null om de beweging toe te staan
     */
    public Location constrainMove(Player player, Location to) {
        Tribute tribute = tributes.get(player.getUniqueId());
        if (tribute == null || !tribute.isAlive()) {
            return null;
        }
        if (state().isLobby()) {
            Location waiting = arena.waitingRoom();
            int radius = settings.waitingRadius();
            if (waiting != null && to.getWorld().equals(waiting.getWorld()) && to.distanceSquared(waiting) > (double) radius * radius) {
                herald.actionBar(player, "waiting.too-far");
                return waiting;
            }
            return null;
        }
        ArenaPoint anchor = tribute.anchor();
        boolean pinned = state() == GameState.PREGAME || (state() == GameState.DEATHMATCH && !deathmatch.fighting());
        if (anchor == null || !pinned || world == null) {
            return null;
        }
        if (anchor.horizontalDistanceSquared(to.getX(), to.getZ()) <= 0.5 && Math.abs(to.getY() - anchor.y()) < 2.5) {
            return null;
        }
        PluginConfig.EarlyLeave mode = state() == GameState.DEATHMATCH ? PluginConfig.EarlyLeave.TELEPORT_BACK : settings.earlyLeave();
        switch (mode) {
            case NOTHING -> {
                return null;
            }
            case TELEPORT_BACK -> {
                herald.actionBar(player, "pregame.left-pedestal");
                Location back = anchor.toLocation(world);
                back.setYaw(to.getYaw());
                back.setPitch(to.getPitch());
                return back;
            }
            case EXPLODE -> {
                Location blast = player.getLocation();
                world.spawnParticle(Particle.EXPLOSION_EMITTER, blast, 1);
                world.playSound(blast, Sound.ENTITY_GENERIC_EXPLODE, 2f, 1f);
                eliminate(tribute, player, Cause.EXPLODED, true, true, true);
                return null;
            }
        }
        return null;
    }

    public void chestOpened(Player player, BlockPos pos) {
        Tribute tribute = tributes.get(player.getUniqueId());
        if (tribute == null || !tribute.isAlive() || !state().isInGame()) {
            return;
        }
        if (airdrops.opened(player, pos)) {
            services.quests().record(player, PluginConfig.QuestType.AIRDROPS, 1, null);
        }
        if (tribute.openChest(pos)) {
            tribute.stats().addChest();
            services.quests().record(player, PluginConfig.QuestType.CHESTS, 1, null);
            services.levels().addXp(player, settings.progression().levels().xpChest());
            if (feastChests.contains(pos)) {
                services.quests().record(player, PluginConfig.QuestType.FEAST_CHESTS, 1, null);
            }
        }
    }

    // ------------------------------------------------------------------ rijken en menu's

    public void chooseKingdom(Player player, String kingdomId) {
        Tribute tribute = tributes.get(player.getUniqueId());
        if (tribute == null || tribute.status() == Tribute.Status.JOINING) {
            return;
        }
        if (!kingdoms.enabled()) {
            herald.send(player, "kingdom.disabled");
            return;
        }
        if (!state().isLobby()) {
            herald.send(player, "kingdom.not-waiting");
            return;
        }
        KingdomSelection.Result result = selection.choose(player.getUniqueId(), kingdomId);
        Component name = kingdoms.get(kingdomId).map(Kingdom::name).orElse(Component.text(kingdomId));
        TagResolver kingdomTag = Placeholder.component("kingdom", name);
        switch (result) {
            case CHOSEN -> {
                herald.send(player, "kingdom.chosen", kingdomTag);
                services.sounds().play(player, SoundPalette.Cue.KINGDOM_SELECT);
                bringParty(player, kingdomId, kingdomTag);
            }
            case SAME -> herald.send(player, "kingdom.already", kingdomTag);
            case FULL -> {
                herald.send(player, "kingdom.full", kingdomTag);
                services.sounds().play(player, SoundPalette.Cue.DENIED);
            }
            case UNKNOWN -> herald.send(player, "kingdom.unknown", Placeholder.unparsed("kingdom", kingdomId));
            case LOCKED -> herald.send(player, "kingdom.locked");
        }
        refreshKingdomMenus();
        ui.markTeamsDirty();
    }

    /** Partygenoten in dezelfde Wachtzaal gaan mee naar het gekozen rijk (als het past). */
    private void bringParty(Player player, String kingdomId, TagResolver kingdomTag) {
        if (!settings.parties().enabled()) {
            return;
        }
        for (UUID mate : services.parties().mates(player.getUniqueId())) {
            Tribute tribute = tributes.get(mate);
            if (tribute == null || tribute.status() == Tribute.Status.JOINING || selection.kingdomOf(mate).filter(kingdomId::equals).isPresent()) {
                continue;
            }
            if (selection.choose(mate, kingdomId) == KingdomSelection.Result.CHOSEN) {
                Player matePlayer = tribute.player();
                if (matePlayer != null) {
                    herald.send(matePlayer, "kingdom.party-followed", kingdomTag, Placeholder.unparsed("player", player.getName()));
                }
            }
        }
    }

    public void openKingdomMenu(Player player) {
        if (!kingdoms.enabled()) {
            herald.send(player, "kingdom.disabled");
            return;
        }
        if (!state().isLobby()) {
            herald.send(player, "kingdom.not-waiting");
            return;
        }
        new KingdomMenu(this, player.getUniqueId()).open(player);
    }

    public RoundExtras extras() {
        return extras;
    }

    public void openKitMenu(Player player) {
        extras.openKitMenu(player);
    }

    public void openOptionMenu(Player player) {
        extras.openOptionMenu(player);
    }

    public void useAbility(Player player) {
        extras.useAbility(player);
    }

    public void openSpectatorMenu(Player player) {
        Tribute tribute = tributes.get(player.getUniqueId());
        if (tribute == null || !tribute.isFallen()) {
            herald.send(player, "spectator.not-spectating");
            return;
        }
        new SpectatorMenu(this).open(player);
    }

    private void refreshKingdomMenus() {
        for (Player player : onlinePlayers()) {
            InventoryHolder holder = player.getOpenInventory().getTopInventory().getHolder(false);
            if (holder instanceof KingdomMenu menu && menu.game() == this) {
                menu.render();
            }
        }
    }
}
