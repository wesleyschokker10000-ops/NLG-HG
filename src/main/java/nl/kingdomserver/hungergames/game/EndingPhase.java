package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.bossbar.BossBar;

/**
 * De kroning: titels, vuurwerk en beloningen, daarna terug naar het Kasteel.
 */
final class EndingPhase extends GamePhase {

    private final Countdown countdown = new Countdown();
    private WinCondition.Outcome outcome = WinCondition.Outcome.NO_WINNER;
    private int fireworkSeconds;

    EndingPhase(Game game) {
        super(game);
    }

    @Override
    GameState state() {
        return GameState.ENDING;
    }

    void outcome(WinCondition.Outcome outcome) {
        this.outcome = outcome;
    }

    @Override
    void enter() {
        countdown.start(game.settings().timers().ending());
        fireworkSeconds = game.settings().crown().fireworkSeconds();
        game.crown(outcome);
    }

    @Override
    void tick() {
        if (fireworkSeconds > 0) {
            fireworkSeconds--;
            game.celebrate(outcome);
        }
        if (countdown.tick() <= 0) {
            game.transition(GameState.RESETTING);
        }
    }

    @Override
    int secondsLeft() {
        return countdown.remaining();
    }

    @Override
    String eventKey() {
        return "event.return";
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
