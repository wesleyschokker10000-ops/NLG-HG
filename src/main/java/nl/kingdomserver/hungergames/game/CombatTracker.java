package nl.kingdomserver.hungergames.game;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Onthoudt wie wie het laatst raakte, zodat een kill (ook bij uitloggen of vallen)
 * naar de laatste aanvaller gaat.
 */
public final class CombatTracker {

    private record Hit(UUID attacker, long at) {
    }

    private final Map<UUID, Hit> lastHits = new HashMap<>();
    private final LongSupplier clock;
    private final long windowMillis;

    public CombatTracker(LongSupplier clock, long windowMillis) {
        this.clock = clock;
        this.windowMillis = windowMillis;
    }

    public void hit(UUID victim, UUID attacker) {
        if (!victim.equals(attacker)) {
            lastHits.put(victim, new Hit(attacker, clock.getAsLong()));
        }
    }

    public Optional<UUID> lastAttacker(UUID victim) {
        Hit hit = lastHits.get(victim);
        if (hit == null || clock.getAsLong() - hit.at() > windowMillis) {
            return Optional.empty();
        }
        return Optional.of(hit.attacker());
    }

    public boolean inCombat(UUID player) {
        return lastAttacker(player).isPresent();
    }

    public void clear(UUID victim) {
        lastHits.remove(victim);
    }

    public void reset() {
        lastHits.clear();
    }
}
