package nl.kingdomserver.hungergames.hook;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.Optional;

/**
 * Koppeling met Vault. Deze klasse wordt alleen geladen als Vault aanwezig is.
 */
public final class VaultHook implements MoneyProvider {

    private final Economy economy;

    private VaultHook(Economy economy) {
        this.economy = economy;
    }

    public static Optional<MoneyProvider> create(Plugin plugin) {
        RegisteredServiceProvider<Economy> registration = plugin.getServer().getServicesManager().getRegistration(Economy.class);
        if (registration == null) {
            return Optional.empty();
        }
        return Optional.of(new VaultHook(registration.getProvider()));
    }

    @Override
    public String deposit(Player player, double amount) {
        EconomyResponse response = economy.depositPlayer(player, amount);
        return response.transactionSuccess() ? economy.format(amount) : null;
    }
}
