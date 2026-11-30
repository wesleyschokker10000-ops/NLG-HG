package nl.kingdomserver.hungergames.hook;

import org.bukkit.entity.Player;

/**
 * Uitbetaling van geldbeloningen. Losgekoppeld van Vault, zodat de plugin zonder Vault werkt.
 */
public interface MoneyProvider {

    /** @return de opgemaakte bedragtekst als het gelukt is, anders null */
    String deposit(Player player, double amount);
}
