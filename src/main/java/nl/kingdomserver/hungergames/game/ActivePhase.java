package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.bossbar.BossBar;

/**
 * De strijd is in volle gang: bijvullen, gastmaal en krimpende muren volgens schema.
 */
final class ActivePhase extends GamePhase {

    ActivePhase(Game game) {
        super(game);
    }

    @Override
    GameState state() {
        return GameState.ACTIVE;
    }

    @Override
    void enter() {
        game.openPvp();
    }

    @Override
    void tick() {
        game.advanceClock();
        if (game.state() != GameState.ACTIVE) {
            return;
        }
        game.checkVictory();
        if (game.state() != GameState.ACTIVE) {
            return;
        }
        if (game.shouldStartDeathmatch()) {
            game.startDeathmatch();
        }
    }

    @Override
    int secondsLeft() {
        return game.upcoming().map(EventSchedule.Upcoming::secondsLeft).orElse(-1);
    }

    @Override
    String eventKey() {
        return game.upcoming().map(EventSchedule.Upcoming::labelKey).orElse("event.none");
    }

    @Override
    float progress() {
        int initial = Math.max(1, game.initialTributes());
        return game.aliveCount() / (float) initial;
    }

    @Override
    BossBar.Color barColor() {
        return BossBar.Color.RED;
    }
}
