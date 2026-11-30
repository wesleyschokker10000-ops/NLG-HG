package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.bossbar.BossBar;

/**
 * De Wachtzaal: wachten tot er genoeg strijders zijn.
 */
final class WaitingPhase extends GamePhase {

    WaitingPhase(Game game) {
        super(game);
    }

    @Override
    GameState state() {
        return GameState.WAITING;
    }

    @Override
    void tick() {
        if (game.prepareCooldownActive()) {
            return;
        }
        int ready = game.aliveCount();
        if (ready >= game.arena().minPlayers() || (game.forced() && ready >= 1)) {
            game.transition(GameState.STARTING);
        }
    }

    @Override
    float progress() {
        return Math.min(1f, game.participantCount() / (float) Math.max(1, game.arena().minPlayers()));
    }

    @Override
    BossBar.Color barColor() {
        return BossBar.Color.WHITE;
    }
}
