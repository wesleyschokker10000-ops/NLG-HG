package nl.kingdomserver.hungergames.game;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombatAndVictoryTest {

    private final UUID henk = UUID.randomUUID();
    private final UUID piet = UUID.randomUUID();
    private final UUID klaas = UUID.randomUUID();

    @Test
    void killGoesToLastAttackerWithinWindow() {
        AtomicLong now = new AtomicLong(1_000);
        CombatTracker tracker = new CombatTracker(now::get, 15_000);
        tracker.hit(henk, piet);
        now.addAndGet(5_000);
        tracker.hit(henk, klaas);
        now.addAndGet(14_000);
        assertEquals(klaas, tracker.lastAttacker(henk).orElseThrow());
        assertTrue(tracker.inCombat(henk));
        now.addAndGet(2_000);
        assertTrue(tracker.lastAttacker(henk).isEmpty());
    }

    @Test
    void selfDamageIsIgnoredAndClearWorks() {
        CombatTracker tracker = new CombatTracker(() -> 0L, 15_000);
        tracker.hit(henk, henk);
        assertFalse(tracker.inCombat(henk));
        tracker.hit(henk, piet);
        tracker.clear(henk);
        assertFalse(tracker.inCombat(henk));
    }

    @Test
    void soloLastStandingWins() {
        Map<UUID, String> alive = new LinkedHashMap<>();
        alive.put(henk, null);
        alive.put(piet, null);
        assertEquals(WinCondition.Kind.CONTINUE, WinCondition.evaluate(alive, false).kind());
        alive.remove(piet);
        WinCondition.Outcome outcome = WinCondition.evaluate(alive, false);
        assertEquals(WinCondition.Kind.WINNER, outcome.kind());
        assertEquals(Set.of(henk), outcome.winners());
        assertNull(outcome.kingdomId());
    }

    @Test
    void nobodyLeftMeansNoChampion() {
        assertEquals(WinCondition.Kind.NO_WINNER, WinCondition.evaluate(Map.of(), false).kind());
        assertEquals(WinCondition.Kind.NO_WINNER, WinCondition.evaluate(Map.of(), true).kind());
    }

    @Test
    void lastKingdomStandingWinsTogether() {
        Map<UUID, String> alive = new LinkedHashMap<>();
        alive.put(henk, "noord");
        alive.put(piet, "noord");
        alive.put(klaas, "zuid");
        assertEquals(WinCondition.Kind.CONTINUE, WinCondition.evaluate(alive, true).kind());
        alive.remove(klaas);
        WinCondition.Outcome outcome = WinCondition.evaluate(alive, true);
        assertEquals(WinCondition.Kind.WINNER, outcome.kind());
        assertEquals(Set.of(henk, piet), outcome.winners());
        assertEquals("noord", outcome.kingdomId());
    }

    @Test
    void strijdersWithoutKingdomFightAlone() {
        Map<UUID, String> alive = new LinkedHashMap<>();
        alive.put(henk, null);
        alive.put(piet, null);
        assertEquals(WinCondition.Kind.CONTINUE, WinCondition.evaluate(alive, true).kind());
    }
}
