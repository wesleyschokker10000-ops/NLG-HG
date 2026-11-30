package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.bossbar.BossBar;

/**
 * Herstel: iedereen keert terug en de gekopieerde speelwereld wordt verwijderd.
 * Daarna gaat het toernooiveld vanzelf weer naar de Wachtzaal-fase.
 */
final class ResettingPhase extends GamePhase {

    ResettingPhase(Game game) {
        super(game);
    }

    @Override
    GameState state() {
        return GameState.RESETTING;
    }

    @Override
    void enter() {
        game.tearDown();
    }

    @Override
    BossBar.Color barColor() {
        return BossBar.Color.WHITE;
    }
}
