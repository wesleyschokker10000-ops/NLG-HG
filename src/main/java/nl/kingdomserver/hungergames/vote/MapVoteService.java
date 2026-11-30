package nl.kingdomserver.hungergames.vote;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import nl.kingdomserver.hungergames.arena.Arena;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.LocationsStore;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.game.GameState;
import nl.kingdomserver.hungergames.party.Parties;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.theme.TimeFormat;
import nl.kingdomserver.hungergames.ui.HotbarItems;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/**
 * De kaartstemming in de lobby. Iedereen in de lobby doet automatisch mee, krijgt een Map Selector
 * en stemt op een vrij toernooiveld. Na de stemtijd gaat iedereen naar de winnende kaart.
 * Draait elke seconde op de main thread.
 */
public final class MapVoteService implements Runnable {

    private static final int COOLDOWN_SECONDS = 3;

    private final ArenaManager arenas;
    private final LocationsStore locations;
    private final ConfigService config;
    private final Herald herald;
    private final SoundPalette sounds;
    private final HotbarItems items;
    private final Predicate<Player> excluded;
    private final Parties parties;
    private final Map<UUID, String> votes = new HashMap<>();
    private java.util.function.BooleanSupplier paused = () -> false;
    private boolean voting;
    private int remaining;
    private int cooldown;

    public MapVoteService(ArenaManager arenas, LocationsStore locations, ConfigService config, Herald herald,
                          SoundPalette sounds, HotbarItems items, Predicate<Player> excluded, Parties parties) {
        this.arenas = arenas;
        this.locations = locations;
        this.config = config;
        this.herald = herald;
        this.sounds = sounds;
        this.items = items;
        this.excluded = excluded;
        this.parties = parties;
    }

    private PluginConfig.MapVote settings() {
        return config.config().mapVote();
    }

    public void pausedWhen(java.util.function.BooleanSupplier paused) {
        this.paused = paused != null ? paused : () -> false;
    }

    public boolean enabled() {
        return settings().enabled() && spawn() != null && !paused.getAsBoolean();
    }

    private Location spawn() {
        return arenas.spawn(config.config().spawnWaitingRoom());
    }

    public boolean voting() {
        return voting;
    }

    public int remaining() {
        return remaining;
    }

    /** Spelers die nu in de lobby staan en meedoen. */
    public List<Player> participants() {
        if (!enabled()) {
            return List.of();
        }
        Location spawn = spawn();
        List<Player> list = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (participates(player, spawn)) {
                list.add(player);
            }
        }
        return list;
    }

    private boolean participates(Player player, Location spawn) {
        Location lobby = locations.hasLobby() ? locations.lobby() : null;
        boolean there = spawn != null && player.getWorld().equals(spawn.getWorld())
                || lobby != null && player.getWorld().equals(lobby.getWorld());
        return there
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                && !player.isDead() && arenas.gameOf(player).isEmpty() && !excluded.test(player);
    }

    /** Geopende velden waar nu niemand in zit. */
    private List<Arena> free() {
        List<Arena> list = new ArrayList<>();
        for (Arena arena : arenas.arenas()) {
            Optional<Game> game = arenas.game(arena);
            if (arena.enabled() && game.isPresent() && game.get().state() == GameState.WAITING && game.get().participantCount() == 0) {
                list.add(arena);
            }
        }
        list.sort((a, b) -> a.name().compareTo(b.name()));
        return list;
    }

    /** Vrije velden die met dit aantal spelers kunnen starten. */
    public List<Arena> candidates(int players) {
        return free().stream().filter(arena -> arena.minPlayers() <= players).toList();
    }

    /** Hoeveel spelers er minstens nodig zijn voor een stemming. */
    private int needed(List<Arena> free) {
        int smallest = free.stream().mapToInt(Arena::minPlayers).min().orElse(settings().minPlayers());
        return Math.max(settings().minPlayers(), smallest);
    }

    public int votes(String arena) {
        int count = 0;
        for (String vote : votes.values()) {
            if (vote.equals(arena)) {
                count++;
            }
        }
        return count;
    }

    public Optional<String> voteOf(UUID player) {
        return Optional.ofNullable(votes.get(player));
    }

    public void vote(Player player, String arenaName) {
        if (!voting || !participants().contains(player)) {
            herald.send(player, "vote.no-vote-running");
            return;
        }
        String name = arenaName.toLowerCase(Locale.ROOT);
        Optional<Arena> arena = candidates(participants().size()).stream().filter(a -> a.name().equals(name)).findFirst();
        if (arena.isEmpty()) {
            herald.send(player, "vote.unknown-map");
            return;
        }
        votes.put(player.getUniqueId(), name);
        herald.send(player, "vote.voted", Placeholder.unparsed("map", displayName(arena.get())));
        sounds.play(player, SoundPalette.Cue.KINGDOM_SELECT);
        refreshMenus();
    }

    public void openMenu(Player player) {
        if (!voting || !participants().contains(player)) {
            herald.send(player, "vote.no-vote-running");
            return;
        }
        new VoteMenu(this, herald, player.getUniqueId()).open(player);
    }

    public static String displayName(Arena arena) {
        String spaced = arena.name().replace('_', ' ').replace('-', ' ');
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    @Override
    public void run() {
        List<Player> players = participants();
        syncSelectors(players);
        if (!enabled()) {
            reset();
            return;
        }
        List<Arena> candidates = candidates(players.size());
        if (!voting) {
            if (cooldown > 0) {
                cooldown--;
                return;
            }
            List<Arena> free = free();
            if (free.isEmpty()) {
                actionBar(players, "vote.waiting-map");
            } else if (players.size() < needed(free) || candidates.isEmpty()) {
                actionBar(players, "vote.waiting-players",
                        Placeholder.unparsed("count", String.valueOf(players.size())),
                        Placeholder.unparsed("min", String.valueOf(needed(free))));
            } else {
                voting = true;
                remaining = settings().seconds();
                votes.clear();
                herald.broadcast(players, "vote.started", Placeholder.unparsed("time", TimeFormat.spoken(remaining)));
                sounds.play(players, SoundPalette.Cue.ANNOUNCE);
            }
            return;
        }
        votes.keySet().removeIf(uuid -> players.stream().noneMatch(p -> p.getUniqueId().equals(uuid)));
        votes.values().removeIf(name -> candidates.stream().noneMatch(a -> a.name().equals(name)));
        if (players.size() < settings().minPlayers() || candidates.isEmpty()) {
            herald.broadcast(players, "vote.cancelled");
            reset();
            refreshMenus();
            return;
        }
        if (remaining <= 0) {
            finish(players, candidates);
            return;
        }
        Optional<Arena> leader = leader(candidates, false);
        if (leader.isPresent() && votes(leader.get().name()) > 0) {
            actionBar(players, "vote.actionbar",
                    Placeholder.unparsed("time", TimeFormat.clock(remaining)),
                    Placeholder.unparsed("leader", displayName(leader.get())),
                    Placeholder.unparsed("votes", String.valueOf(votes(leader.get().name()))));
        } else {
            actionBar(players, "vote.actionbar-none", Placeholder.unparsed("time", TimeFormat.clock(remaining)));
        }
        if (remaining <= 5) {
            sounds.play(players, remaining <= 3 ? SoundPalette.Cue.COUNTDOWN_FINAL : SoundPalette.Cue.COUNTDOWN);
        }
        remaining--;
    }

    /** Meeste stemmen wint; bij gelijkspel of zonder stemmen beslist het lot. */
    private Optional<Arena> leader(List<Arena> candidates, boolean randomTies) {
        int best = -1;
        List<Arena> top = new ArrayList<>();
        for (Arena arena : candidates) {
            int count = votes(arena.name());
            if (count > best) {
                best = count;
                top.clear();
            }
            if (count == best) {
                top.add(arena);
            }
        }
        if (top.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(randomTies ? top.get(ThreadLocalRandom.current().nextInt(top.size())) : top.get(0));
    }

    private void finish(List<Player> players, List<Arena> candidates) {
        Arena winner = leader(candidates, true).orElseThrow();
        int winnerVotes = votes(winner.name());
        reset();
        closeMenus();
        TagResolver map = Placeholder.unparsed("map", displayName(winner));
        TagResolver count = Placeholder.unparsed("votes", String.valueOf(winnerVotes));
        herald.broadcast(players, "vote.chosen", map, count);
        herald.titleAll(players, "vote.chosen-title", "vote.chosen-subtitle", Herald.LONG_TITLE, map, count);
        sounds.play(players, SoundPalette.Cue.START_BELL);

        // party's gaan als groepje: past de hele party niet meer, dan wacht hij samen op de volgende ronde
        Map<UUID, Player> byId = new HashMap<>();
        for (Player player : players) {
            byId.put(player.getUniqueId(), player);
        }
        List<List<UUID>> groups = new ArrayList<>(parties.groups(new ArrayList<>(byId.keySet())));
        Collections.shuffle(groups);
        groups.sort((a, b) -> Integer.compare(b.size(), a.size()));
        int room = winner.maxPlayers();
        for (List<UUID> group : groups) {
            boolean fits = group.size() <= room;
            for (UUID uuid : group) {
                Player player = byId.get(uuid);
                if (!fits || room <= 0) {
                    herald.send(player, "vote.overflow");
                    continue;
                }
                removeSelectors(player.getInventory());
                Game.JoinResult result = arenas.join(player, winner);
                if (result == Game.JoinResult.PENDING) {
                    room--;
                } else {
                    herald.send(player, "vote.overflow");
                }
            }
        }
    }

    private void actionBar(List<Player> players, String key, TagResolver... tags) {
        for (Player player : players) {
            herald.actionBar(player, key, tags);
        }
    }

    private void reset() {
        voting = false;
        remaining = 0;
        votes.clear();
        cooldown = COOLDOWN_SECONDS;
    }

    /** Lobbyspelers hebben precies één Map Selector; alle anderen geen. */
    private void syncSelectors(List<Player> players) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            boolean in = players.contains(player);
            PlayerInventory inventory = player.getInventory();
            int found = 0;
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                ItemStack item = inventory.getItem(slot);
                if (items.type(item).filter(t -> t == HotbarItems.Type.MAP_SELECTOR).isPresent()) {
                    found++;
                    if (!in || found > 1) {
                        inventory.setItem(slot, null);
                    }
                }
            }
            if (in && found == 0) {
                give(inventory);
            }
        }
    }

    private void give(PlayerInventory inventory) {
        int preferred = settings().slot();
        ItemStack current = inventory.getItem(preferred);
        if (current == null || current.isEmpty()) {
            inventory.setItem(preferred, items.mapSelector());
            return;
        }
        int free = inventory.firstEmpty();
        if (free >= 0) {
            inventory.setItem(free, items.mapSelector());
        }
    }

    public void removeSelectors(PlayerInventory inventory) {
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (items.type(inventory.getItem(slot)).filter(t -> t == HotbarItems.Type.MAP_SELECTOR).isPresent()) {
                inventory.setItem(slot, null);
            }
        }
    }

    /** Bij afsluiten: niemand houdt een Map Selector over. */
    public void shutdown() {
        closeMenus();
        for (Player player : Bukkit.getOnlinePlayers()) {
            removeSelectors(player.getInventory());
        }
    }

    private void refreshMenus() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof VoteMenu menu) {
                menu.render();
            }
        }
    }

    private void closeMenus() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof VoteMenu) {
                player.closeInventory();
            }
        }
    }

    Map<Arena, Integer> standings() {
        Map<Arena, Integer> map = new LinkedHashMap<>();
        for (Arena arena : candidates(participants().size())) {
            map.put(arena, votes(arena.name()));
        }
        return map;
    }
}
