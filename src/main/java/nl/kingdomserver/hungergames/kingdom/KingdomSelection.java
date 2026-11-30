package nl.kingdomserver.hungergames.kingdom;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.random.RandomGenerator;

/**
 * De rijkskeuze van de strijders in één ronde. Bestaat alleen zolang de ronde duurt,
 * dus elke ronde kiest iedereen opnieuw.
 * <p>
 * Bij Rijkenstrijd ({@code balanced}) bewaakt deze klasse dat rijken niet te ongelijk worden.
 */
public final class KingdomSelection {

    public enum Result { CHOSEN, SAME, FULL, UNKNOWN, LOCKED }

    private final List<String> kingdomIds;
    private final boolean balanced;
    private final int maxDifference;
    private final int capacity;
    private final Map<UUID, String> choices = new ConcurrentHashMap<>();
    private volatile int maxPerKingdom;
    private boolean locked;

    /**
     * @param kingdomIds    beschikbare rijken
     * @param balanced      true bij Rijkenstrijd of eerlijke verdeling
     * @param maxDifference maximaal verschil tussen grootste en kleinste (bezette) rijk
     * @param capacity      maximaal aantal strijders in de arena
     */
    public KingdomSelection(List<String> kingdomIds, boolean balanced, int maxDifference, int capacity) {
        this.kingdomIds = List.copyOf(kingdomIds);
        this.balanced = balanced;
        this.maxDifference = maxDifference;
        this.capacity = capacity;
    }

    /** Maximaal aantal spelers per kingdom (0 = onbeperkt, 1 = Solo, 2 = Duo). */
    public int maxPerKingdom() {
        return maxPerKingdom;
    }

    public void maxPerKingdom(int maxPerKingdom) {
        this.maxPerKingdom = Math.max(0, maxPerKingdom);
    }

    public List<String> kingdomIds() {
        return kingdomIds;
    }

    public Result choose(UUID player, String kingdomId) {
        if (locked) {
            return Result.LOCKED;
        }
        if (!kingdomIds.contains(kingdomId)) {
            return Result.UNKNOWN;
        }
        if (kingdomId.equals(choices.get(player))) {
            return Result.SAME;
        }
        if (!canJoin(player, kingdomId)) {
            return Result.FULL;
        }
        choices.put(player, kingdomId);
        return Result.CHOSEN;
    }

    /** Mag deze speler zich (nu) bij dit rijk aansluiten? */
    public boolean canJoin(UUID player, String kingdomId) {
        String current = choices.get(player);
        if (kingdomId.equals(current)) {
            return true;
        }
        Map<String, Integer> after = counts();
        if (current != null) {
            after.merge(current, -1, Integer::sum);
        }
        int target = after.getOrDefault(kingdomId, 0) + 1;
        // Solo (1) of Duo (2) harde limiet per kingdom
        if (maxPerKingdom > 0 && target > maxPerKingdom) {
            return false;
        }
        if (!balanced) {
            return true;
        }
        int smallestOther = Integer.MAX_VALUE;
        for (Map.Entry<String, Integer> entry : after.entrySet()) {
            if (!entry.getKey().equals(kingdomId) && entry.getValue() > 0) {
                smallestOther = Math.min(smallestOther, entry.getValue());
            }
        }
        if (smallestOther == Integer.MAX_VALUE) {
            // nog geen tegenstander: er zitten 0 spelers in andere teams, dus niet meer dan maxDifference toestaan
            int limit = Math.min(Math.max(1, maxDifference), Math.max(1, (int) Math.ceil(capacity / 2.0)));
            return target <= limit;
        }
        return target - smallestOther <= maxDifference;
    }

    public Optional<String> kingdomOf(UUID player) {
        return Optional.ofNullable(choices.get(player));
    }

    public int count(String kingdomId) {
        int count = 0;
        for (String choice : choices.values()) {
            if (choice.equals(kingdomId)) {
                count++;
            }
        }
        return count;
    }

    public List<UUID> members(String kingdomId) {
        List<UUID> members = new ArrayList<>();
        for (Map.Entry<UUID, String> entry : choices.entrySet()) {
            if (entry.getValue().equals(kingdomId)) {
                members.add(entry.getKey());
            }
        }
        return members;
    }

    /** Zet een rijk vast, ook na {@link #lock()} en zonder balanscontrole (voor party's of speciale gamestyles zoals Empire). */
    public void force(UUID player, String kingdomId) {
        if (kingdomId != null && !kingdomId.isEmpty()) {
            choices.put(player, kingdomId);
        }
    }

    /**
     * Wijst in SOLO-modus willekeurig een rijk toe aan elke speler die geen rijk heeft gekozen.
     *
     * @return de nieuw toegewezen spelers met hun rijk
     */
    public Map<UUID, String> assignRandomRemaining(Collection<UUID> players, RandomGenerator random) {
        Map<UUID, String> assigned = new LinkedHashMap<>();
        if (kingdomIds.isEmpty()) {
            return assigned;
        }
        for (UUID player : players) {
            if (!choices.containsKey(player)) {
                String picked = kingdomIds.get(random.nextInt(kingdomIds.size()));
                choices.put(player, picked);
                assigned.put(player, picked);
            }
        }
        return assigned;
    }

    /**
     * Verdeelt alle spelers (met behoud van party-groepen) eerlijk over precies twee zijden,
     * bijvoorbeeld Empire tegen één willekeurig kingdom.
     */
    public Map<UUID, String> assignTwoSides(Collection<UUID> players, List<List<UUID>> partyGroups,
                                            String sideA, String sideB, RandomGenerator random) {
        choices.clear();
        Map<UUID, String> assigned = new LinkedHashMap<>();
        List<List<UUID>> groups = new ArrayList<>();
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        for (List<UUID> group : partyGroups) {
            List<UUID> present = group.stream().filter(players::contains).toList();
            if (!present.isEmpty()) {
                groups.add(present);
                seen.addAll(present);
            }
        }
        for (UUID player : players) {
            if (seen.add(player)) {
                groups.add(List.of(player));
            }
        }
        shuffle(groups, random);
        groups.sort((a, b) -> Integer.compare(b.size(), a.size()));
        int countA = 0;
        int countB = 0;
        for (List<UUID> group : groups) {
            String target;
            if (countA < countB) {
                target = sideA;
            } else if (countB < countA) {
                target = sideB;
            } else {
                target = random.nextBoolean() ? sideA : sideB;
            }
            for (UUID player : group) {
                choices.put(player, target);
                assigned.put(player, target);
            }
            if (target.equals(sideA)) {
                countA += group.size();
            } else {
                countB += group.size();
            }
        }
        return assigned;
    }

    public void remove(UUID player) {
        choices.remove(player);
    }

    public void lock() {
        locked = true;
    }

    public boolean locked() {
        return locked;
    }

    public Map<UUID, String> choices() {
        return Collections.unmodifiableMap(choices);
    }

    /**
     * Wijst een rijk toe aan strijders zonder keuze, zodat er teams ontstaan:
     * eerst worden twee rijken bezet, daarna wordt aangevuld bij het kleinste bezette rijk.
     *
     * @return de nieuw toegewezen strijders
     */
    public Map<UUID, String> assignRemaining(Collection<UUID> players, RandomGenerator random) {
        Map<UUID, String> assigned = new LinkedHashMap<>();
        if (kingdomIds.isEmpty()) {
            return assigned;
        }
        List<UUID> open = new ArrayList<>();
        for (UUID player : players) {
            if (!choices.containsKey(player)) {
                open.add(player);
            }
        }
        shuffle(open, random);
        for (UUID player : open) {
            Map<String, Integer> counts = counts();
            List<String> occupied = new ArrayList<>();
            for (String id : kingdomIds) {
                if (counts.getOrDefault(id, 0) > 0) {
                    occupied.add(id);
                }
            }
            List<String> candidates = occupied.size() >= 2 ? occupied : kingdomIds;
            if (occupied.size() == 1 && kingdomIds.size() > 1) {
                candidates = new ArrayList<>(kingdomIds);
                candidates.removeAll(occupied);
            }
            String chosen = smallest(candidates, counts, random);
            choices.put(player, chosen);
            assigned.put(player, chosen);
        }
        return assigned;
    }

    /**
     * Zorgt dat er minstens twee rijken strijden. Kozen alle strijders hetzelfde rijk,
     * dan wordt de helft willekeurig naar een ander rijk verplaatst.
     *
     * @return de verplaatste strijders met hun nieuwe rijk
     */
    public Map<UUID, String> ensureRivalry(RandomGenerator random) {
        Map<UUID, String> moved = new LinkedHashMap<>();
        if (choices.size() < 2 || kingdomIds.size() < 2) {
            return moved;
        }
        Map<String, Integer> counts = counts();
        if (counts.size() > 1) {
            return moved;
        }
        String only = counts.keySet().iterator().next();
        List<String> others = new ArrayList<>(kingdomIds);
        others.remove(only);
        String target = others.get(random.nextInt(others.size()));
        List<UUID> members = members(only);
        shuffle(members, random);
        for (int i = 0; i < members.size() / 2; i++) {
            choices.put(members.get(i), target);
            moved.put(members.get(i), target);
        }
        return moved;
    }

    /**
     * Handhaaft een harde limiet per kingdom (1 bij Solo, 2 bij Duo):
     * als een kingdom door een late stemwissel te veel spelers heeft, worden extra spelers verplaatst
     * naar een vrij kingdom met minder dan {@code cap} spelers.
     */
    public Map<UUID, String> enforceMaxPerKingdom(Collection<UUID> players, int cap, RandomGenerator random) {
        Map<UUID, String> moved = new LinkedHashMap<>();
        if (cap <= 0 || kingdomIds.isEmpty()) {
            return moved;
        }
        java.util.Set<UUID> active = new java.util.HashSet<>(players);
        Map<String, List<UUID>> byKingdom = new LinkedHashMap<>();
        for (UUID player : active) {
            String k = choices.get(player);
            if (k != null) {
                byKingdom.computeIfAbsent(k, key -> new ArrayList<>()).add(player);
            }
        }
        for (Map.Entry<String, List<UUID>> entry : byKingdom.entrySet()) {
            List<UUID> members = entry.getValue();
            if (members.size() <= cap) {
                continue;
            }
            shuffle(members, random);
            while (members.size() > cap) {
                UUID excess = members.remove(members.size() - 1);
                Map<String, Integer> counts = counts();
                List<String> open = kingdomIds.stream().filter(id -> counts.getOrDefault(id, 0) < cap).toList();
                if (open.isEmpty()) {
                    // Meer spelers dan cap * aantal kingdoms: zet bij kleinste kingdom
                    String fallback = smallest(kingdomIds, counts, random);
                    choices.put(excess, fallback);
                    moved.put(excess, fallback);
                } else {
                    String target = smallest(open, counts, random);
                    choices.put(excess, target);
                    moved.put(excess, target);
                }
            }
        }
        return moved;
    }

    /**
     * Wijst spelers zonder keuze toe met respect voor de limiet per kingdom:
     * - cap == 1 (Solo): elke speler krijgt een eigen leeg kingdom.
     * - cap == 2 (Duo): vult eerst half-volle kingdoms (1 speler -> 2), opent daarna nieuwe kingdoms van 2.
     */
    public Map<UUID, String> assignWithCap(Collection<UUID> players, int cap, RandomGenerator random) {
        Map<UUID, String> assigned = new LinkedHashMap<>();
        if (kingdomIds.isEmpty()) {
            return assigned;
        }
        List<UUID> open = new ArrayList<>();
        for (UUID player : players) {
            if (!choices.containsKey(player)) {
                open.add(player);
            }
        }
        shuffle(open, random);
        for (UUID player : open) {
            Map<String, Integer> counts = counts();
            String chosen;
            if (cap == 1) {
                List<String> empty = kingdomIds.stream().filter(id -> counts.getOrDefault(id, 0) == 0).toList();
                chosen = empty.isEmpty() ? smallest(kingdomIds, counts, random) : empty.get(random.nextInt(empty.size()));
            } else {
                // Duo (cap == 2): eerst een bestaand kingdom met 1 speler aanvullen naar 2 (zodat iedereen een duo-maat krijgt),
                // tenzij er nog maar 1 team is en we een tweede team nodig hebben.
                List<String> partial = kingdomIds.stream().filter(id -> {
                    int c = counts.getOrDefault(id, 0);
                    return c > 0 && c < cap;
                }).toList();
                long occupiedCount = kingdomIds.stream().filter(id -> counts.getOrDefault(id, 0) > 0).count();
                List<String> empty = kingdomIds.stream().filter(id -> counts.getOrDefault(id, 0) == 0).toList();
                if (occupiedCount < 2 && !empty.isEmpty()) {
                    chosen = empty.get(random.nextInt(empty.size()));
                } else if (!partial.isEmpty()) {
                    chosen = smallest(partial, counts, random);
                } else if (!empty.isEmpty()) {
                    chosen = empty.get(random.nextInt(empty.size()));
                } else {
                    chosen = smallest(kingdomIds, counts, random);
                }
            }
            choices.put(player, chosen);
            assigned.put(player, chosen);
        }
        return assigned;
    }

    /**
     * Verdeelt spelers eerlijk over alle bezette kingdoms zodat het verschil tussen het grootste
     * en kleinste bezette kingdom nooit groter is dan {@code maxDifference}.
     * Spelers die NIET in {@code preferredStay} staan (bijv. solo-spelers) worden als eerste verplaatst
     * zodat party's zo veel mogelijk bij elkaar blijven.
     *
     * @return de verplaatste spelers met hun nieuwe kingdom
     */
    public Map<UUID, String> rebalance(Collection<UUID> players, java.util.Set<UUID> preferredStay, RandomGenerator random) {
        Map<UUID, String> moved = new LinkedHashMap<>();
        if (players.size() < 2 || kingdomIds.size() < 2) {
            return moved;
        }
        java.util.Set<UUID> active = new java.util.HashSet<>(players);
        int allowedDiff = Math.max(1, maxDifference);
        int safety = players.size() * 2;
        while (safety-- > 0) {
            Map<String, List<UUID>> byKingdom = new LinkedHashMap<>();
            for (UUID player : active) {
                String k = choices.get(player);
                if (k != null) {
                    byKingdom.computeIfAbsent(k, key -> new ArrayList<>()).add(player);
                }
            }
            if (byKingdom.size() < 2) {
                break;
            }
            String biggest = null;
            String smallest = null;
            int max = Integer.MIN_VALUE;
            int min = Integer.MAX_VALUE;
            for (Map.Entry<String, List<UUID>> entry : byKingdom.entrySet()) {
                int size = entry.getValue().size();
                if (size > max) {
                    max = size;
                    biggest = entry.getKey();
                }
                if (size < min) {
                    min = size;
                    smallest = entry.getKey();
                }
            }
            if (biggest == null || smallest == null || max - min <= allowedDiff) {
                break;
            }
            List<UUID> candidates = new ArrayList<>(byKingdom.get(biggest));
            List<UUID> movableFirst = candidates.stream().filter(u -> !preferredStay.contains(u)).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
            List<UUID> pool = movableFirst.isEmpty() ? candidates : movableFirst;
            UUID picked = pool.get(random.nextInt(pool.size()));
            choices.put(picked, smallest);
            moved.put(picked, smallest);
        }
        return moved;
    }

    private Map<String, Integer> counts() {
        Map<String, Integer> counts = new HashMap<>();
        for (String choice : choices.values()) {
            counts.merge(choice, 1, Integer::sum);
        }
        return counts;
    }

    private static String smallest(List<String> candidates, Map<String, Integer> counts, RandomGenerator random) {
        int min = Integer.MAX_VALUE;
        List<String> best = new ArrayList<>();
        for (String id : candidates) {
            int count = counts.getOrDefault(id, 0);
            if (count < min) {
                min = count;
                best.clear();
                best.add(id);
            } else if (count == min) {
                best.add(id);
            }
        }
        return best.get(random.nextInt(best.size()));
    }

    private static <T> void shuffle(List<T> list, RandomGenerator random) {
        for (int i = list.size() - 1; i > 0; i--) {
            Collections.swap(list, i, random.nextInt(i + 1));
        }
    }
}
