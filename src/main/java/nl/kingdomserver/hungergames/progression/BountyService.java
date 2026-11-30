package nl.kingdomserver.hungergames.progression;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.game.Tribute;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-game Premies (Bounties): automatische premies bij kill-streaks én handmatige premies via /premie <speler> <coins>.
 */
public final class BountyService {

    private final ConfigService config;
    private final CoinService coins;
    private final Herald herald;
    private final SoundPalette sounds;
    private final Map<UUID, Integer> bounties = new ConcurrentHashMap<>();

    public BountyService(ConfigService config, CoinService coins, Herald herald, SoundPalette sounds) {
        this.config = config;
        this.coins = coins;
        this.herald = herald;
        this.sounds = sounds;
    }

    public int bountyOf(UUID uuid) {
        return bounties.getOrDefault(uuid, 0);
    }

    public void clear(UUID uuid) {
        bounties.remove(uuid);
    }

    /** Verhoogt automatisch de premie wanneer een speler op een kill-streak komt. */
    public void onKillStreak(Game game, Tribute killer, int kills) {
        PluginConfig.BountyConfig cfg = config.config().progression().bounties();
        if (!cfg.enabled() || kills < cfg.streakStart()) {
            return;
        }
        int target = Math.min(cfg.maxCoins(), cfg.baseCoins() + (kills - cfg.streakStart()) * cfg.perKillCoins());
        int current = bountyOf(killer.uuid());
        if (target > current) {
            bounties.put(killer.uuid(), target);
            herald.broadcast(game.onlinePlayers(), "bounty.placed-streak",
                    Placeholder.component("player", game.displayName(killer)),
                    Placeholder.unparsed("amount", String.valueOf(target)));
            sounds.play(game.onlinePlayers(), SoundPalette.Cue.ANNOUNCE);
        }
    }

    /** Handmatige premie geplaatst door een speler in hetzelfde toernooi (/premie <speler> <coins>). */
    public void placeManual(Game game, Player setter, Player target, int amount) {
        PluginConfig.BountyConfig cfg = config.config().progression().bounties();
        if (!cfg.enabled()) {
            return;
        }
        if (setter.equals(target)) {
            herald.send(setter, "bounty.self");
            return;
        }
        if (amount < cfg.minManualCoins()) {
            herald.send(setter, "bounty.too-low", Placeholder.unparsed("min", String.valueOf(cfg.minManualCoins())));
            return;
        }
        if (game.tribute(target.getUniqueId()).filter(Tribute::isAlive).isEmpty()) {
            herald.send(setter, "bounty.invalid-target");
            return;
        }
        if (coins.balance(setter.getUniqueId()) < amount) {
            herald.send(setter, "bounty.too-few-coins");
            sounds.play(setter, SoundPalette.Cue.DENIED);
            return;
        }
        coins.add(setter, -amount);
        int total = bounties.merge(target.getUniqueId(), amount, Integer::sum);
        herald.broadcast(game.onlinePlayers(), "bounty.placed-manual",
                Placeholder.unparsed("setter", setter.getName()),
                Placeholder.unparsed("target", target.getName()),
                Placeholder.unparsed("amount", String.valueOf(total)));
        sounds.play(game.onlinePlayers(), SoundPalette.Cue.ANNOUNCE);
    }

    /** Keert de premie uit aan de killer als het slachtoffer een premie had. Geeft true als er een premie was. */
    public boolean claimOnKill(Game game, Tribute victim, Tribute killer) {
        Integer amount = bounties.remove(victim.uuid());
        if (amount == null || amount <= 0 || killer == null) {
            return false;
        }
        Player killerPlayer = killer.player();
        if (killerPlayer != null) {
            coins.add(killerPlayer, amount);
            sounds.play(killerPlayer, SoundPalette.Cue.CROWN);
        }
        herald.broadcast(game.onlinePlayers(), "bounty.claimed",
                Placeholder.component("killer", game.displayName(killer)),
                Placeholder.component("victim", game.displayName(victim)),
                Placeholder.unparsed("amount", String.valueOf(amount)));
        return true;
    }
}
