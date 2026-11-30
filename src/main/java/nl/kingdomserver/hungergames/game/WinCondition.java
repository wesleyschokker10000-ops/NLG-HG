package nl.kingdomserver.hungergames.game;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Bepaalt of het toernooi beslist is.
 */
public final class WinCondition {

    public enum Kind { CONTINUE, WINNER, NO_WINNER }

    /**
     * @param winners    de levende winnaars (bij Rijkenstrijd: alle levende leden van het winnende rijk)
     * @param kingdomId  het winnende rijk bij Rijkenstrijd, anders null
     */
    public record Outcome(Kind kind, Set<UUID> winners, String kingdomId) {
        public static final Outcome CONTINUE = new Outcome(Kind.CONTINUE, Set.of(), null);
        public static final Outcome NO_WINNER = new Outcome(Kind.NO_WINNER, Set.of(), null);

        public boolean decided() {
            return kind != Kind.CONTINUE;
        }
    }

    private WinCondition() {
    }

    /**
     * @param alive levende strijders met hun rijk (null = zonder rijk)
     * @param teams true bij Rijkenstrijd: leden van hetzelfde rijk winnen samen
     */
    public static Outcome evaluate(Map<UUID, String> alive, boolean teams) {
        if (alive.isEmpty()) {
            return Outcome.NO_WINNER;
        }
        if (!teams) {
            return alive.size() == 1 ? new Outcome(Kind.WINNER, Set.copyOf(alive.keySet()), null) : Outcome.CONTINUE;
        }
        Set<String> sides = new HashSet<>();
        for (Map.Entry<UUID, String> entry : alive.entrySet()) {
            // strijders zonder rijk vormen hun eigen kant
            sides.add(entry.getValue() == null ? "solo:" + entry.getKey() : "rijk:" + entry.getValue());
            if (sides.size() > 1) {
                return Outcome.CONTINUE;
            }
        }
        String kingdom = alive.values().iterator().next();
        return new Outcome(Kind.WINNER, Set.copyOf(alive.keySet()), kingdom);
    }
}
