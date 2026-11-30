package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Bevroren op de pedestals rond De Schatkamer. Rondkijken mag.
 */
final class PregamePhase extends GamePhase {

    private final Countdown countdown = new Countdown();

    PregamePhase(Game game) {
        super(game);
    }

    @Override
    GameState state() {
        return GameState.PREGAME;
    }

    @Override
    void enter() {
        game.startRound();
        countdown.start(game.settings().timers().pregame());
    }

    @Override
    void tick() {
        int left = countdown.remaining();
        if (left <= 0) {
            game.transition(GameState.GRACE);
            return;
        }
        List<Player> online = game.onlinePlayers();
        if (left <= 5 || left == 10) {
            game.herald().titleAll(online, "pregame.title", "pregame.subtitle", Herald.SHORT_TITLE,
                    Placeholder.unparsed("time", String.valueOf(left)));
        }
        game.services().sounds().play(online, left <= 3 ? SoundPalette.Cue.COUNTDOWN_FINAL : SoundPalette.Cue.COUNTDOWN);
        countdown.tick();
    }

    @Override
    void effectTick(int ticks) {
        game.pedestalEffects(ticks);
    }

    @Override
    void exit() {
        game.unfreezeAll();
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
