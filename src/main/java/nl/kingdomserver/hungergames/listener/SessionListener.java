package nl.kingdomserver.hungergames.listener;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.config.LocationsStore;
import nl.kingdomserver.hungergames.cosmetic.CosmeticService;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.party.Parties;
import nl.kingdomserver.hungergames.player.PlayerStateService;
import nl.kingdomserver.hungergames.progression.AchievementService;
import nl.kingdomserver.hungergames.progression.BattlePassService;
import nl.kingdomserver.hungergames.progression.CrateService;
import nl.kingdomserver.hungergames.progression.DailyStreakService;
import nl.kingdomserver.hungergames.progression.KingdomMasteryService;
import nl.kingdomserver.hungergames.progression.LevelService;
import nl.kingdomserver.hungergames.quest.QuestService;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.stats.StatsService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.ui.LobbyUi;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;
import java.util.UUID;

/**
 * Inloggen en uitloggen: herstel na een crash, statistieken laden, en combat-log
 * (uitloggen tijdens de strijd telt als sneuvelen).
 */
public final class SessionListener implements Listener {

    private final ArenaManager arenas;
    private final PlayerStateService states;
    private final LocationsStore locations;
    private final StatsService stats;
    private final Herald herald;
    private final PointsService points;
    private final CoinService coins;
    private final CosmeticService cosmetics;
    private final QuestService quests;
    private final Parties parties;
    private final LobbyUi lobbyUi;
    private final LevelService levels;
    private final DailyStreakService streaks;
    private final BattlePassService pass;
    private final AchievementService achievements;
    private final KingdomMasteryService mastery;
    private final CrateService crates;

    public SessionListener(ArenaManager arenas, PlayerStateService states, LocationsStore locations, StatsService stats, Herald herald,
                           PointsService points, CoinService coins, CosmeticService cosmetics, QuestService quests,
                           Parties parties, LobbyUi lobbyUi, LevelService levels, DailyStreakService streaks,
                           BattlePassService pass, AchievementService achievements, KingdomMasteryService mastery,
                           CrateService crates) {
        this.arenas = arenas;
        this.states = states;
        this.locations = locations;
        this.stats = stats;
        this.herald = herald;
        this.points = points;
        this.coins = coins;
        this.cosmetics = cosmetics;
        this.quests = quests;
        this.parties = parties;
        this.lobbyUi = lobbyUi;
        this.levels = levels;
        this.streaks = streaks;
        this.pass = pass;
        this.achievements = achievements;
        this.mastery = mastery;
        this.crates = crates;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        states.recover(player, locations::lobby, recovered -> herald.send(recovered, "end.shutdown"));
        UUID uuid = player.getUniqueId();
        stats.load(uuid, player.getName());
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

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        arenas.gameOf(player).ifPresent(game -> game.leave(player, Game.LeaveReason.QUIT));
        lobbyUi.detach(player);
        UUID uuid = player.getUniqueId();
        stats.unload(uuid);
        points.unload(uuid);
        coins.unload(uuid);
        cosmetics.unload(uuid);
        quests.unload(uuid);
        levels.unload(uuid);
        streaks.unload(uuid);
        pass.unload(uuid);
        achievements.unload(uuid);
        mastery.unload(uuid);
        crates.unload(uuid);
        List<UUID> mates = parties.mates(player.getUniqueId());
        parties.leave(player.getUniqueId());
        for (UUID mate : mates) {
            Player online = Bukkit.getPlayer(mate);
            if (online != null) {
                herald.send(online, "party.member-left", Placeholder.unparsed("player", player.getName()));
            }
        }
    }
}
