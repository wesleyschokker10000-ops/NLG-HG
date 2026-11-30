package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.theme.TimeFormat;

/**
 * De wapenstilstand: het toernooi is begonnen, maar PvP is nog niet toegestaan.
 */
final class GracePhase extends GamePhase {

    private final Countdown countdown = new Countdown();

    GracePhase(Game game) {
        super(game);
    }

    @Override
    GameState state() {
        return GameState.GRACE;
    }

    @Override
    void enter() {
        game.beginFight();
        countdown.start(game.graceDuration());
    }

    @Override
    void tick() {
        game.advanceClock();
        if (game.state() != GameState.GRACE) {
            return;
        }
        game.checkVictory();
        if (game.state() != GameState.GRACE) {
            return;
        }
        int left = countdown.tick();
        if (left <= 0) {
            game.transition(GameState.ACTIVE);
            return;
        }
        if (left == 30 || left == 10 || left <= 5) {
            game.herald().broadcast(game.onlinePlayers(), "grace.warning", Placeholder.unparsed("time", TimeFormat.spoken(left)));
        }
    }

    @Override
    int secondsLeft() {
        return countdown.remaining();
    }

    @Override
    String eventKey() {
        return "event.grace-end";
    }

    @Override
    float progress() {
        return countdown.progress();
    }

    @Override
    BossBar.Color barColor() {
        return BossBar.Color.GREEN;
    }
}
