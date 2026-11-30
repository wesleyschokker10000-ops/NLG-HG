package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.theme.TimeFormat;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Aftellen in de Wachtzaal, met trommels en heraut-titels. Versnelt als de zaal vol is.
 * Tijdens het aftellen wordt de speelwereld alvast gekopieerd.
 */
final class StartingPhase extends GamePhase {

    private static final int FORCED_SECONDS = 10;

    private final Countdown countdown = new Countdown();
    private boolean announcedPreparing;

    StartingPhase(Game game) {
        super(game);
    }

    @Override
    GameState state() {
        return GameState.STARTING;
    }

    @Override
    void enter() {
        announcedPreparing = false;
        countdown.start(game.settings().timers().lobbyCountdown());
        List<Player> online = game.onlinePlayers();
        if (game.forced()) {
            countdown.shortenTo(FORCED_SECONDS);
            game.herald().broadcast(online, "countdown.forced", time(countdown.remaining()));
        } else if (game.isFull()) {
            countdown.shortenTo(game.settings().timers().fullCountdown());
            game.herald().broadcast(online, "countdown.accelerated", time(countdown.remaining()));
        } else {
            game.herald().broadcast(online, "countdown.started", time(countdown.remaining()));
        }
        game.services().sounds().play(online, SoundPalette.Cue.ANNOUNCE);
        game.prepareWorld();
    }

    void forceShorten() {
        if (countdown.shortenTo(Math.min(countdown.remaining(), FORCED_SECONDS))) {
            game.herald().broadcast(game.onlinePlayers(), "countdown.forced", time(countdown.remaining()));
        }
    }

    @Override
    void tick() {
        int ready = game.aliveCount();
        int needed = game.forced() ? 1 : game.arena().minPlayers();
        if (ready < needed) {
            game.herald().broadcast(game.onlinePlayers(), "countdown.cancelled");
            game.transition(GameState.WAITING);
            return;
        }
        if (game.isFull() && countdown.shortenTo(game.settings().timers().fullCountdown())) {
            game.herald().broadcast(game.onlinePlayers(), "countdown.accelerated", time(countdown.remaining()));
        }
        int left = countdown.remaining();
        if (left <= 0) {
            if (game.world() != null) {
                game.transition(GameState.PREGAME);
            } else if (!announcedPreparing) {
                announcedPreparing = true;
                game.herald().broadcast(game.onlinePlayers(), "countdown.preparing");
            }
            return;
        }
        announce(left);
        countdown.tick();
    }

    private void announce(int left) {
        if (!Countdown.isAnnouncement(left)) {
            return;
        }
        List<Player> online = game.onlinePlayers();
        if (left >= 10) {
            game.herald().broadcast(online, "countdown.tick", time(left));
        }
        if (left <= 5) {
            game.herald().titleAll(online, "countdown.title", "countdown.subtitle", Herald.SHORT_TITLE,
                    Placeholder.unparsed("time", String.valueOf(left)));
        }
        game.services().sounds().play(online, left <= 3 ? SoundPalette.Cue.COUNTDOWN_FINAL : SoundPalette.Cue.COUNTDOWN);
    }

    private static net.kyori.adventure.text.minimessage.tag.resolver.TagResolver time(int seconds) {
        return Placeholder.unparsed("time", TimeFormat.spoken(seconds));
    }

    @Override
    int secondsLeft() {
        return countdown.remaining();
    }

    @Override
    String eventKey() {
        return "event.start";
    }

    @Override
    float progress() {
        return countdown.progress();
    }

    @Override
    BossBar.Color barColor() {
        return BossBar.Color.YELLOW;
    }
}
