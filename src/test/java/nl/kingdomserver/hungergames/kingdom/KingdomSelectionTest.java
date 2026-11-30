package nl.kingdomserver.hungergames.kingdom;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomSelectionTest {

    private static final List<String> KINGDOMS = List.of("noord", "zuid", "oost", "west");

    private static List<UUID> players(int count) {
        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            players.add(UUID.randomUUID());
        }
        return players;
    }

    @Test
    void soloModeAllowsAnyChoice() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, false, 1, 12);
        for (UUID player : players(6)) {
            assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(player, "noord"));
        }
        assertEquals(6, selection.count("noord"));
    }

    @Test
    void reportsSameUnknownAndLocked() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, false, 1, 12);
        UUID henk = UUID.randomUUID();
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(henk, "zuid"));
        assertEquals(KingdomSelection.Result.SAME, selection.choose(henk, "zuid"));
        assertEquals(KingdomSelection.Result.UNKNOWN, selection.choose(henk, "atlantis"));
        selection.lock();
        assertEquals(KingdomSelection.Result.LOCKED, selection.choose(henk, "noord"));
        assertEquals("zuid", selection.kingdomOf(henk).orElseThrow());
    }

    @Test
    void balancedModeLimitsDifferenceBetweenKingdoms() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, true, 1, 12);
        List<UUID> p = players(4);
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(0), "noord"));
        // noord heeft al 1 speler en geen ander team heeft spelers -> 2 vs 0 is niet eerlijk -> FULL
        assertEquals(KingdomSelection.Result.FULL, selection.choose(p.get(1), "noord"));
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(1), "zuid"));
        // nu 1-1: noord mag naar 2 (2 vs 1 is verschil 1)
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(2), "noord"));
        // noord 3 tegen zuid 1 zou een verschil van 2 geven -> FULL
        assertEquals(KingdomSelection.Result.FULL, selection.choose(p.get(3), "noord"));
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(3), "zuid"));
    }

    @Test
    void singleKingdomBlocksSecondPlayerWhenNoOtherTeamHasPlayers() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, true, 1, 6);
        List<UUID> p = players(3);
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(0), "west"));
        assertEquals(KingdomSelection.Result.FULL, selection.choose(p.get(1), "west"));
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(1), "oost"));
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(2), "west"));
    }

    @Test
    void switchingFromBiggestKingdomIsAllowed() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, true, 1, 12);
        List<UUID> p = players(3);
        selection.choose(p.get(0), "noord");
        selection.choose(p.get(1), "zuid");
        selection.choose(p.get(2), "noord");
        assertTrue(selection.canJoin(p.get(0), "zuid"));
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(0), "zuid"));
        assertEquals(1, selection.count("noord"));
        assertEquals(2, selection.count("zuid"));
    }

    @Test
    void assignRemainingCreatesTwoTeamsWhenNobodyChose() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, true, 1, 12);
        List<UUID> p = players(8);
        Map<UUID, String> assigned = selection.assignRemaining(p, new Random(7));
        assertEquals(8, assigned.size());
        Set<String> used = new HashSet<>(assigned.values());
        assertEquals(2, used.size(), "verwacht twee teams, kreeg " + used);
        for (String kingdom : used) {
            assertEquals(4, selection.count(kingdom));
        }
    }

    @Test
    void assignRemainingFillsSmallestOccupiedKingdom() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, true, 2, 12);
        List<UUID> p = players(5);
        selection.choose(p.get(0), "noord");
        selection.choose(p.get(1), "noord");
        selection.choose(p.get(2), "zuid");
        selection.assignRemaining(p, new Random(3));
        assertEquals(5, selection.choices().size());
        assertEquals(Set.of("noord", "zuid"), new HashSet<>(selection.choices().values()));
        assertTrue(Math.abs(selection.count("noord") - selection.count("zuid")) <= 1);
    }

    @Test
    void ensureRivalrySplitsASingleKingdom() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, false, 1, 12);
        List<UUID> p = players(6);
        for (UUID player : p) {
            selection.choose(player, "oost");
        }
        Map<UUID, String> moved = selection.ensureRivalry(new Random(11));
        assertEquals(3, moved.size());
        assertEquals(3, selection.count("oost"));
        String other = moved.values().iterator().next();
        assertEquals(3, selection.count(other));
    }

    @Test
    void ensureRivalryLeavesMixedKingdomsAlone() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, true, 1, 12);
        List<UUID> p = players(2);
        selection.choose(p.get(0), "noord");
        selection.choose(p.get(1), "zuid");
        assertTrue(selection.ensureRivalry(new Random(1)).isEmpty());
    }

    @Test
    void removingAPlayerFreesTheSpot() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, true, 1, 12);
        UUID henk = UUID.randomUUID();
        selection.choose(henk, "noord");
        selection.remove(henk);
        assertEquals(0, selection.count("noord"));
        assertTrue(selection.kingdomOf(henk).isEmpty());
    }

    @Test
    void assignRandomRemainingGivesEveryoneAKingdomInSoloMode() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, false, 1, 12);
        List<UUID> p = players(6);
        selection.choose(p.get(0), "noord");
        Map<UUID, String> assigned = selection.assignRandomRemaining(p, new Random(42));
        assertEquals(5, assigned.size());
        assertEquals("noord", selection.kingdomOf(p.get(0)).orElseThrow());
        for (UUID player : p) {
            assertTrue(selection.kingdomOf(player).isPresent(), "elke speler moet een kingdom krijgen");
            assertTrue(KINGDOMS.contains(selection.kingdomOf(player).orElseThrow()));
        }
    }

    @Test
    void assignTwoSidesSplitsEmpireVsRandomKingdomKeepingPartiesTogether() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, false, 1, 12);
        List<UUID> p = players(6);
        List<UUID> party = List.of(p.get(0), p.get(1));
        Map<UUID, String> assigned = selection.assignTwoSides(p, List.of(party), "empire", "noord", new Random(9));
        assertEquals(6, assigned.size());
        assertEquals(selection.kingdomOf(p.get(0)), selection.kingdomOf(p.get(1)), "party blijft samen");
        assertEquals(3, selection.count("empire"));
        assertEquals(3, selection.count("noord"));
    }

    @Test
    void rebalanceFairlyDistributesSkewedKingdomsAndKeepsPartiesIntact() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, false, 1, 24);
        List<UUID> p = players(13);
        // 12 spelers kozen noord (incl. een party van 2), 1 speler koos zuid
        for (int i = 0; i < 12; i++) {
            selection.choose(p.get(i), "noord");
        }
        selection.choose(p.get(12), "zuid");
        Set<UUID> party = Set.of(p.get(0), p.get(1));

        Map<UUID, String> moved = selection.rebalance(p, party, new Random(123));
        assertEquals(5, moved.size());
        assertEquals(7, selection.count("noord"));
        assertEquals(6, selection.count("zuid"));
        assertEquals("noord", selection.kingdomOf(p.get(0)).orElseThrow(), "party-speler 1 blijft bij voorkeur staan");
        assertEquals("noord", selection.kingdomOf(p.get(1)).orElseThrow(), "party-speler 2 blijft bij voorkeur staan");
    }

    @Test
    void rebalanceBalancesThreeOccupiedKingdomsWithinMaxDifference() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, false, 1, 24);
        List<UUID> p = players(10);
        // 6 op noord, 2 op zuid, 2 op oost -> moet 4-3-3 worden
        for (int i = 0; i < 6; i++) selection.choose(p.get(i), "noord");
        selection.choose(p.get(6), "zuid");
        selection.choose(p.get(7), "zuid");
        selection.choose(p.get(8), "oost");
        selection.choose(p.get(9), "oost");

        selection.rebalance(p, Set.of(), new Random(7));
        int min = Math.min(selection.count("noord"), Math.min(selection.count("zuid"), selection.count("oost")));
        int max = Math.max(selection.count("noord"), Math.max(selection.count("zuid"), selection.count("oost")));
        assertTrue(max - min <= 1, "verschil moet <= 1 zijn, kreeg min=" + min + " max=" + max);
        assertEquals(10, selection.count("noord") + selection.count("zuid") + selection.count("oost"));
    }

    @Test
    void soloCapAllowsOnlyOnePlayerPerKingdom() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, false, 1, 12);
        selection.maxPerKingdom(1);
        List<UUID> p = players(4);
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(0), "noord"));
        assertEquals(KingdomSelection.Result.FULL, selection.choose(p.get(1), "noord"));
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(1), "zuid"));

        Map<UUID, String> assigned = selection.assignWithCap(p, 1, new Random(17));
        assertEquals(2, assigned.size());
        for (String kingdom : KINGDOMS) {
            assertEquals(1, selection.count(kingdom), "in Solo mag elk kingdom max 1 speler hebben");
        }
    }

    @Test
    void duoCapAllowsTwoPlayersPerKingdomAndBlocksThird() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, false, 1, 12);
        selection.maxPerKingdom(2);
        List<UUID> p = players(6);
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(0), "noord"));
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(1), "noord"));
        assertEquals(KingdomSelection.Result.FULL, selection.choose(p.get(2), "noord"));
        assertEquals(KingdomSelection.Result.CHOSEN, selection.choose(p.get(2), "zuid"));

        Map<UUID, String> assigned = selection.assignWithCap(p, 2, new Random(23));
        assertEquals(3, assigned.size());
        for (String kingdom : KINGDOMS) {
            assertTrue(selection.count(kingdom) <= 2, "in Duo mag elk kingdom max 2 spelers hebben");
        }
        assertEquals(2, selection.count("zuid"), "half-vol duo-kingdom wordt eerst aangevuld");
    }

    @Test
    void enforceMaxPerKingdomMovesExcessPlayersWhenModeSwitchesToSoloOrDuo() {
        KingdomSelection selection = new KingdomSelection(KINGDOMS, false, 1, 12);
        List<UUID> p = players(4);
        for (UUID player : p) {
            selection.choose(player, "noord");
        }
        Map<UUID, String> movedDuo = selection.enforceMaxPerKingdom(p, 2, new Random(5));
        assertEquals(2, movedDuo.size());
        assertEquals(2, selection.count("noord"));

        Map<UUID, String> movedSolo = selection.enforceMaxPerKingdom(p, 1, new Random(5));
        assertTrue(movedSolo.size() >= 1);
        for (String kingdom : KINGDOMS) {
            assertTrue(selection.count(kingdom) <= 1, "na enforceMaxPerKingdom(1) max 1 speler per kingdom");
        }
    }
}
