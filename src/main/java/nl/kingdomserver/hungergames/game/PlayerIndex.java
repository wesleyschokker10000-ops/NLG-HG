package nl.kingdomserver.hungergames.game;

import org.bukkit.Location;

import java.util.UUID;

/**
 * Houdt bij welke speler in welk toernooi zit (geïmplementeerd door de ArenaManager).
 */
public interface PlayerIndex {

    void bind(UUID player, Game game);

    void unbind(UUID player, Game game);

    /**
     * Waar spelers buiten een toernooi horen: de Wachtzaal van de gekozen kaart (leeg = de eerste kaart
     * met een Wachtzaal), anders de lobby. Null als geen van beide is ingesteld.
     */
    Location spawn(String waitingRoomArena);
}
