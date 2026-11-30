package nl.kingdomserver.hungergames.ui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.LocationsStore;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.cosmetic.CosmeticCategory;
import nl.kingdomserver.hungergames.cosmetic.CosmeticService;
import nl.kingdomserver.hungergames.cosmetic.PrefixFormatter;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.PlayerStats;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.stats.RankTitles;
import nl.kingdomserver.hungergames.stats.StatsService;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Beheert de Lobby: lobby-scoreboard, tab-header/footer, tab-prefixen en lobby-hotbaritems (Winkel & Arrow Trails)
 * voor iedereen die niet in een toernooi zit.
 */
public final class LobbyUi implements Runnable {

    private final ArenaManager arenas;
    private final LocationsStore locations;
    private final ConfigService config;
    private final Herald herald;
    private final StatsService stats;
    private final PointsService points;
    private final CoinService coins;
    private final CosmeticService cosmetics;
    private final PrefixFormatter prefixes;
    private final HotbarItems items;
    private final Supplier<RankTitles> ranks;
    private final Predicate<Player> excluded;
    private final Supplier<Component> weeklyStatus;
    private final Map<UUID, GameScoreboard> boards = new HashMap<>();

    public LobbyUi(ArenaManager arenas, LocationsStore locations, ConfigService config, Herald herald,
                   StatsService stats, PointsService points, CoinService coins, CosmeticService cosmetics,
                   PrefixFormatter prefixes, HotbarItems items, Supplier<RankTitles> ranks,
                   Predicate<Player> excluded, Supplier<Component> weeklyStatus) {
        this.arenas = arenas;
        this.locations = locations;
        this.config = config;
        this.herald = herald;
        this.stats = stats;
        this.points = points;
        this.coins = coins;
        this.cosmetics = cosmetics;
        this.prefixes = prefixes;
        this.items = items;
        this.ranks = ranks;
        this.excluded = excluded;
        this.weeklyStatus = weeklyStatus;
    }

    /** Staat deze speler in de lobby (buiten een toernooi)? */
    public boolean inLobby(Player player) {
        if (arenas.gameOf(player).isPresent()) {
            return false;
        }
        Location spawn = arenas.spawn(config.config().spawnWaitingRoom());
        Location lobby = locations.hasLobby() ? locations.lobby() : null;
        if (spawn == null && lobby == null) {
            return true;
        }
        return (spawn != null && player.getWorld().equals(spawn.getWorld()))
                || (lobby != null && player.getWorld().equals(lobby.getWorld()));
    }

    public boolean getsLobbyHotbar(Player player) {
        return inLobby(player)
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                && !player.isDead()
                && !excluded.test(player);
    }

    /** Werkt direct de tabnaam van één speler bij (bijv. direct na wisselen van prefix). */
    public void refreshPlayer(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        if (arenas.gameOf(player).isPresent()) {
            arenas.gameOf(player).ifPresent(game -> game.refreshTeams());
            return;
        }
        if (config.config().tab().prefixesEnabled()) {
            player.playerListName(prefixes.tabDisplayName(player, Optional.empty(), false));
        }
    }

    public void detach(Player player) {
        GameScoreboard board = boards.remove(player.getUniqueId());
        if (board != null && arenas.gameOf(player).isEmpty()) {
            player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
        removeLobbyItems(player.getInventory());
    }

    @Override
    public void run() {
        PluginConfig cfg = config.config();
        PluginConfig.Lobby lobby = cfg.lobby();
        Set<UUID> onlineIds = new HashSet<>();
        int onlineCount = Bukkit.getOnlinePlayers().size();
        Component tournamentComponent = weeklyStatus.get();

        // Bouw teamspecificatie voor tab/naamplaatje in de lobby
        Map<String, GameScoreboard.TeamSpec> lobbyTeams = new HashMap<>();
        if (cfg.tab().prefixesEnabled()) {
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (arenas.gameOf(other).isEmpty()) {
                    Component prefix = prefixes.tabPrefix(other, Optional.empty());
                    String teamId = "lb_" + other.getName().toLowerCase(java.util.Locale.ROOT);
                    if (teamId.length() > 12) {
                        teamId = "lb_" + Integer.toHexString(other.getUniqueId().hashCode());
                    }
                    lobbyTeams.put(teamId, new GameScoreboard.TeamSpec(prefixes.nameColor(other), prefix, Set.of(other.getName())));
                }
            }
        }

        List<String> layout = herald.rawList("scoreboard.lobby");
        Component title = herald.render("scoreboard.lobby-title");

        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            onlineIds.add(uuid);
            if (arenas.gameOf(player).isPresent()) {
                // In een game: GameUi beheert scoreboard/tab/items
                boards.remove(uuid);
                continue;
            }
            boolean inLobby = inLobby(player);
            if (!inLobby) {
                GameScoreboard old = boards.remove(uuid);
                if (old != null) {
                    player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
                }
                removeLobbyItems(player.getInventory());
                continue;
            }

            // Tab prefix
            if (cfg.tab().prefixesEnabled()) {
                player.playerListName(prefixes.tabDisplayName(player, Optional.empty(), false));
            }

            // Lobby items (Shop & Arrow Trails)
            syncLobbyItems(player, lobby, cfg.cosmetics().enabled());

            // Persoonlijke placeholders
            Optional<PlayerStats> playerStats = stats.cached(uuid);
            int wins = playerStats.map(PlayerStats::wins).orElse(0);
            int kills = playerStats.map(PlayerStats::kills).orElse(0);
            int deaths = playerStats.map(PlayerStats::deaths).orElse(0);
            int chests = playerStats.map(PlayerStats::chestsOpened).orElse(0);
            int coinBal = coins.balance(uuid);
            int pointBal = points.balance(uuid);
            Component rank = herald.parse(ranks.get().titleFor(wins));
            Component customPrefix = cosmetics.equipped(uuid, CosmeticCategory.PREFIX)
                    .map(item -> item.name())
                    .orElseGet(() -> herald.render("shop.none"));

            TagResolver tags = TagResolver.resolver(
                    Placeholder.unparsed("player", player.getName()),
                    Placeholder.component("rank", rank),
                    Placeholder.unparsed("coins", String.valueOf(coinBal)),
                    Placeholder.unparsed("points", String.valueOf(pointBal)),
                    Placeholder.unparsed("wins", String.valueOf(wins)),
                    Placeholder.unparsed("kills", String.valueOf(kills)),
                    Placeholder.unparsed("deaths", String.valueOf(deaths)),
                    Placeholder.unparsed("chests", String.valueOf(chests)),
                    Placeholder.component("custom_prefix", customPrefix),
                    Placeholder.component("tournament", tournamentComponent),
                    Placeholder.unparsed("online", String.valueOf(onlineCount)));

            if (lobby.scoreboard()) {
                GameScoreboard board = boards.computeIfAbsent(uuid, k -> {
                    GameScoreboard created = new GameScoreboard(title);
                    player.setScoreboard(created.scoreboard());
                    return created;
                });
                if (player.getScoreboard() != board.scoreboard()) {
                    player.setScoreboard(board.scoreboard());
                }
                board.title(title);
                List<Component> lines = new ArrayList<>(layout.size());
                for (String raw : layout) {
                    lines.add(herald.parse(raw, tags));
                }
                board.lines(lines);
                if (cfg.tab().prefixesEnabled()) {
                    board.teams(lobbyTeams);
                }
            } else {
                GameScoreboard old = boards.remove(uuid);
                if (old != null) {
                    player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
                }
            }

            if (lobby.tablist()) {
                player.sendPlayerListHeaderAndFooter(
                        herald.render("tab.lobby-header", tags),
                        herald.render("tab.lobby-footer", tags));
            }
        }
        boards.keySet().removeIf(id -> !onlineIds.contains(id));
    }

    private void syncLobbyItems(Player player, PluginConfig.Lobby lobby, boolean cosmeticsEnabled) {
        boolean eligible = getsLobbyHotbar(player) && cosmeticsEnabled;
        syncItem(player.getInventory(), HotbarItems.Type.LOBBY_SHOP, lobby.shopSlot(), eligible && lobby.shopSlot() >= 0, items::lobbyShop);
        syncItem(player.getInventory(), HotbarItems.Type.ARROW_TRAILS, lobby.trailsSlot(), eligible && lobby.trailsSlot() >= 0, items::arrowTrails);
    }

    private void syncItem(PlayerInventory inventory, HotbarItems.Type type, int preferredSlot, boolean shouldHave, Supplier<ItemStack> supplier) {
        int found = 0;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (items.type(inventory.getItem(slot)).filter(t -> t == type).isPresent()) {
                found++;
                if (!shouldHave || found > 1) {
                    inventory.setItem(slot, null);
                }
            }
        }
        if (shouldHave && found == 0) {
            ItemStack current = inventory.getItem(preferredSlot);
            if (current == null || current.isEmpty()) {
                inventory.setItem(preferredSlot, supplier.get());
            } else {
                int free = inventory.firstEmpty();
                if (free >= 0) {
                    inventory.setItem(free, supplier.get());
                }
            }
        }
    }

    public void removeLobbyItems(PlayerInventory inventory) {
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            Optional<HotbarItems.Type> type = items.type(inventory.getItem(slot));
            if (type.filter(t -> t == HotbarItems.Type.LOBBY_SHOP || t == HotbarItems.Type.ARROW_TRAILS).isPresent()) {
                inventory.setItem(slot, null);
            }
        }
    }

    public void shutdown() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            detach(player);
        }
        boards.clear();
    }
}
