package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.bossbar.BossBar;

/**
 * Gedrag van één fase. {@link #tick()} wordt elke seconde aangeroepen;
 * overgangen naar een andere fase gebeuren alleen vanuit tick of van buitenaf.
 */
abstract class GamePhase {

    protected final Game game;

    GamePhase(Game game) {
        this.game = game;
    }

    abstract GameState state();

    void enter() {
    }

    void tick() {
    }

    void exit() {
    }

    /** Elke 5 ticks, voor vloeiende effecten. */
    void effectTick(int ticks) {
    }

    /** Resterende seconden voor de weergave, of -1. */
    int secondsLeft() {
        return -1;
    }

    /** Berichtsleutel van waar naartoe wordt afgeteld. */
    String eventKey() {
        return "event.none";
    }

    float progress() {
        return 1f;
    }

    BossBar.Color barColor() {
        return BossBar.Color.YELLOW;
    }
}
