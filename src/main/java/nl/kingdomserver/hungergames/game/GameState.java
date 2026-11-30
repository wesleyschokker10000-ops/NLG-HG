package nl.kingdomserver.hungergames.game;

import java.util.Locale;

/**
 * De fases van een toernooi.
 */
public enum GameState {
    WAITING, STARTING, PREGAME, GRACE, ACTIVE, DEATHMATCH, ENDING, RESETTING;

    /** Sleutel in messages.yml, bijvoorbeeld {@code state.grace}. */
    public String messageKey() {
        return "state." + name().toLowerCase(Locale.ROOT);
    }

    /** Spelers staan in de Wachtzaal en kunnen nog in- en uitstappen. */
    public boolean isLobby() {
        return this == WAITING || this == STARTING;
    }

    /** Het toernooi is bezig: er wordt (bijna) gevochten en sneuvelen telt. */
    public boolean isInGame() {
        return this == PREGAME || this == GRACE || this == ACTIVE || this == DEATHMATCH;
    }
}
