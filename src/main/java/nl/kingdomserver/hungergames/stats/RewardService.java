package nl.kingdomserver.hungergames.stats;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.hook.MoneyProvider;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Deelt beloningen uit volgens config.yml: Strijdpunten, console-commands en (met Vault) geld.
 */
public final class RewardService {

    private final Herald herald;
    private final Logger logger;
    private final Supplier<Optional<MoneyProvider>> money;
    private final PointsService points;
    private final CoinService coins;

    public RewardService(Herald herald, Logger logger, Supplier<Optional<MoneyProvider>> money, PointsService points, CoinService coins) {
        this.herald = herald;
        this.logger = logger;
        this.money = money;
        this.points = points;
        this.coins = coins;
    }

    public void give(Player player, PluginConfig.RewardSet reward) {
        for (String command : reward.commands()) {
            String resolved = command.replace("<player>", player.getName()).replace("%player%", player.getName());
            if (resolved.startsWith("/")) {
                resolved = resolved.substring(1);
            }
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), resolved);
            } catch (RuntimeException ex) {
                logger.log(Level.WARNING, "Beloningscommand '" + resolved + "' faalde", ex);
            }
        }
        if (reward.points() > 0 && points != null) {
            points.add(player, reward.points());
        }
        if (reward.coins() > 0 && coins != null) {
            coins.reward(player, reward.coins());
        }
        if (reward.money() > 0) {
            money.get().ifPresent(provider -> {
                String formatted = provider.deposit(player, reward.money());
                if (formatted != null) {
                    herald.send(player, "reward.money", Placeholder.unparsed("amount", formatted));
                }
            });
        }
    }
}
