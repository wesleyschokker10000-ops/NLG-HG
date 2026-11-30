package nl.kingdomserver.hungergames.arena;

import nl.kingdomserver.hungergames.config.ConfigIssues;
import nl.kingdomserver.hungergames.config.LocationsStore;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.game.GameServices;
import nl.kingdomserver.hungergames.game.PlayerIndex;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

/**
 * De enige ingang voor arena's: beheer, setup en lopende toernooien.
 */
public final class ArenaManager implements PlayerIndex {

    public enum ToggleResult { OK, ALREADY, INCOMPLETE, TEMPLATE_BUSY, GAME_RUNNING }

    private final ArenaRepository repository;
    private final TemplateWorldService templates;
    private final LocationsStore locations;
    private final Logger logger;
    private final Map<String, Arena> arenas = new LinkedHashMap<>();
    private final Map<String, Game> games = new LinkedHashMap<>();
    private final Map<UUID, Game> playerGames = new HashMap<>();
    private GameServices services;

    public ArenaManager(ArenaRepository repository, TemplateWorldService templates, LocationsStore locations, Logger logger) {
        this.repository = repository;
        this.templates = templates;
        this.locations = locations;
        this.logger = logger;
    }

    /** Laadt alle arena's en start toernooien voor de geopende velden. */
    public void start(GameServices gameServices, ConfigIssues issues) {
        this.services = gameServices;
        arenas.clear();
        arenas.putAll(repository.parseAll(repository.readAllRaw(), issues));
        for (Arena arena : arenas.values()) {
            if (arena.enabled()) {
                openGame(arena);
            }
            if (!games.containsKey(arena.name())) {
                showClosed(arena);
            }
        }
    }

    /** Werkt de toegangsborden van een gesloten veld bij; open velden doen dat zelf elke seconde. */
    public void refreshSigns(Arena arena) {
        if (!games.containsKey(arena.name())) {
            showClosed(arena);
        }
    }

    /** Zet de toegangsborden van een gesloten veld op "Gesloten". */
    private void showClosed(Arena arena) {
        services.signs().update(arena.name(), services.herald().render("state.disabled"), 0, arena.maxPlayers());
    }

    private void openGame(Arena arena) {
        if (!checklist(arena).isEmpty()) {
            logger.warning("Toernooiveld " + arena.name() + " is niet compleet en blijft gesloten.");
            arena.enabled(false);
            return;
        }
        if (!templates.unloadTemplate(arena.templateWorld(), locations.lobby())) {
            logger.warning("Template van " + arena.name() + " kon niet worden vrijgegeven; het veld blijft gesloten.");
            arena.enabled(false);
            return;
        }
        games.put(arena.name(), new Game(services, arena, this));
    }

    // ------------------------------------------------------------------ PlayerIndex

    @Override
    public void bind(UUID player, Game game) {
        playerGames.put(player, game);
    }

    @Override
    public void unbind(UUID player, Game game) {
        playerGames.remove(player, game);
    }

    // ------------------------------------------------------------------ opvragen

    public Collection<Arena> arenas() {
        return Collections.unmodifiableCollection(arenas.values());
    }

    public Optional<Arena> arena(String name) {
        return Optional.ofNullable(arenas.get(name.toLowerCase(Locale.ROOT)));
    }

    public boolean exists(String name) {
        return arenas.containsKey(name.toLowerCase(Locale.ROOT));
    }

    public Optional<Game> game(Arena arena) {
        return Optional.ofNullable(games.get(arena.name()));
    }

    public Collection<Game> games() {
        return Collections.unmodifiableCollection(games.values());
    }

    public Optional<Game> gameOf(Player player) {
        return Optional.ofNullable(playerGames.get(player.getUniqueId()));
    }

    public Optional<Game> gameOf(UUID player) {
        return Optional.ofNullable(playerGames.get(player));
    }

    public Optional<Game> gameByWorld(World world) {
        if (!TemplateWorldService.isGameWorld(world)) {
            return Optional.empty();
        }
        for (Game game : games.values()) {
            if (world.equals(game.world())) {
                return Optional.of(game);
            }
        }
        return Optional.empty();
    }

    /** Berichtsleutel voor de status van deze arena, bijvoorbeeld {@code state.waiting}. */
    public String stateKey(Arena arena) {
        Game game = games.get(arena.name());
        if (game != null) {
            return game.state().messageKey();
        }
        return "state.disabled";
    }

    public int playerCount(Arena arena) {
        Game game = games.get(arena.name());
        return game == null ? 0 : game.participantCount();
    }

    // ------------------------------------------------------------------ spelen

    public Game.JoinResult join(Player player, Arena arena) {
        if (playerGames.containsKey(player.getUniqueId())) {
            return Game.JoinResult.ALREADY_PLAYING;
        }
        Game game = games.get(arena.name());
        if (game == null) {
            return Game.JoinResult.DISABLED;
        }
        return game.join(player);
    }

    // ------------------------------------------------------------------ beheer

    public Arena create(String name, String template) {
        Arena arena = new Arena(name.toLowerCase(Locale.ROOT), template);
        arenas.put(arena.name(), arena);
        save(arena);
        return arena;
    }

    public void save(Arena arena) {
        repository.save(arena);
    }

    public ToggleResult delete(Arena arena) {
        if (arena.enabled()) {
            return ToggleResult.GAME_RUNNING;
        }
        arenas.remove(arena.name());
        repository.delete(arena.name());
        return ToggleResult.OK;
    }

    public List<ArenaSetupChecklist.Missing> checklist(Arena arena) {
        return ArenaSetupChecklist.check(arena, templates.templateExists(arena.templateWorld()), locations.hasLobby());
    }

    public ToggleResult enable(Arena arena) {
        if (arena.enabled()) {
            return ToggleResult.ALREADY;
        }
        if (!checklist(arena).isEmpty()) {
            return ToggleResult.INCOMPLETE;
        }
        if (!templates.unloadTemplate(arena.templateWorld(), locations.lobby())) {
            return ToggleResult.TEMPLATE_BUSY;
        }
        arena.enabled(true);
        save(arena);
        games.put(arena.name(), new Game(services, arena, this));
        return ToggleResult.OK;
    }

    public ToggleResult disable(Arena arena) {
        if (!arena.enabled()) {
            return ToggleResult.ALREADY;
        }
        Game game = games.get(arena.name());
        if (game != null && !game.isIdle()) {
            return ToggleResult.GAME_RUNNING;
        }
        if (game != null) {
            game.dispose();
            games.remove(arena.name());
        }
        arena.enabled(false);
        save(arena);
        showClosed(arena);
        return ToggleResult.OK;
    }

    public boolean forceStart(Arena arena) {
        Game game = games.get(arena.name());
        return game != null && game.forceStart();
    }

    public boolean stop(Arena arena) {
        Game game = games.get(arena.name());
        return game != null && game.stop();
    }

    /**
     * Herleest de arenabestanden. Velden waar een toernooi loopt, worden overgeslagen
     * en houden hun huidige opzet tot het toernooi voorbij is.
     */
    public CompletableFuture<Integer> reloadArenas(ConfigIssues issues) {
        return repository.readAllRawAsync().thenApplyAsync(raw -> {
            Map<String, Arena> parsed = repository.parseAll(raw, issues);
            int skipped = 0;
            for (Map.Entry<String, Arena> entry : parsed.entrySet()) {
                Arena updated = entry.getValue();
                Game game = games.get(entry.getKey());
                if (game != null) {
                    if (!updated.enabled() || !game.replaceArena(updated)) {
                        skipped++;
                        continue;
                    }
                }
                arenas.put(entry.getKey(), updated);
                if (game == null && updated.enabled()) {
                    openGame(updated);
                }
            }
            if (skipped > 0) {
                logger.info(skipped + " toernooiveld(en) niet herladen omdat er een toernooi loopt.");
            }
            return skipped;
        }, services.tasks().main());
    }

    /** Server stopt: iedereen herstellen, speelwerelden unloaden. */
    public void shutdown() {
        for (Game game : games.values()) {
            game.shutdown();
        }
        games.clear();
        playerGames.clear();
    }

    @Override
    public Location spawn(String waitingRoomArena) {
        Location room = null;
        if (waitingRoomArena != null && !waitingRoomArena.isBlank()) {
            room = arena(waitingRoomArena).map(Arena::waitingRoom).orElse(null);
        } else {
            room = arenas.values().stream().sorted((a, b) -> a.name().compareTo(b.name()))
                    .map(Arena::waitingRoom).filter(java.util.Objects::nonNull).findFirst().orElse(null);
        }
        if (room != null) {
            return room;
        }
        return locations.hasLobby() ? locations.lobby() : null;
    }

    public TemplateWorldService templates() {
        return templates;
    }

    public LocationsStore locations() {
        return locations;
    }
}
