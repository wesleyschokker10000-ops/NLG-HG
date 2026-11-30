package nl.kingdomserver.hungergames.party;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Party's: kleine groepjes die samen een toernooi in gaan, in hetzelfde rijk spelen
 * en (als dat aan staat) elkaar niet kunnen raken. Alleen in het geheugen; na een
 * herstart of uitloggen is de party weg. Alles draait op de main thread.
 */
public final class Parties {

    public enum InviteResult { SENT, SELF, ALREADY_MEMBER, IN_OTHER_PARTY, FULL, NOT_LEADER }

    public enum AcceptResult { JOINED, NO_INVITE, EXPIRED, FULL, ALREADY_IN_PARTY }

    /** Een party; de eerste in de lijst is de leider. */
    public static final class Party {
        private final String id;
        private final Set<UUID> members = new LinkedHashSet<>();

        Party(String id, UUID leader) {
            this.id = id;
            members.add(leader);
        }

        public String id() {
            return id;
        }

        public UUID leader() {
            return members.iterator().next();
        }

        public List<UUID> members() {
            return List.copyOf(members);
        }

        public int size() {
            return members.size();
        }
    }

    private record Invite(String partyId, long expiresAt) {
    }

    private final LongSupplier clock;
    private final Map<UUID, Party> partyOf = new HashMap<>();
    private final Map<String, Party> parties = new HashMap<>();
    private final Map<UUID, Map<UUID, Invite>> invites = new HashMap<>();
    private int counter;

    public Parties(LongSupplier clock) {
        this.clock = clock;
    }

    public Optional<Party> of(UUID player) {
        return Optional.ofNullable(partyOf.get(player));
    }

    /** Partygenoten van deze speler (zonder de speler zelf). */
    public List<UUID> mates(UUID player) {
        Party party = partyOf.get(player);
        if (party == null) {
            return List.of();
        }
        List<UUID> mates = new ArrayList<>(party.members);
        mates.remove(player);
        return mates;
    }

    public boolean together(UUID a, UUID b) {
        Party party = partyOf.get(a);
        return party != null && !a.equals(b) && party == partyOf.get(b);
    }

    /**
     * Nodigt iemand uit. Wie nog geen party heeft, wordt automatisch leider van een nieuwe.
     */
    public InviteResult invite(UUID leader, UUID target, int maxSize, long validMillis) {
        if (leader.equals(target)) {
            return InviteResult.SELF;
        }
        Party party = partyOf.get(leader);
        if (party != null && !party.leader().equals(leader)) {
            return InviteResult.NOT_LEADER;
        }
        if (party != null && party.members.contains(target)) {
            return InviteResult.ALREADY_MEMBER;
        }
        if (inRealParty(target)) {
            return InviteResult.IN_OTHER_PARTY;
        }
        if (party != null && party.size() >= maxSize) {
            return InviteResult.FULL;
        }
        if (party == null) {
            party = new Party("p" + (++counter), leader);
            parties.put(party.id, party);
            partyOf.put(leader, party);
        }
        invites.computeIfAbsent(target, key -> new HashMap<>()).put(leader, new Invite(party.id, clock.getAsLong() + validMillis));
        return InviteResult.SENT;
    }

    /** Leiders die deze speler nog geldig hebben uitgenodigd. */
    public List<UUID> invitesFor(UUID target) {
        Map<UUID, Invite> map = invites.getOrDefault(target, Map.of());
        long now = clock.getAsLong();
        List<UUID> leaders = new ArrayList<>();
        for (Map.Entry<UUID, Invite> entry : map.entrySet()) {
            if (entry.getValue().expiresAt() >= now && parties.containsKey(entry.getValue().partyId())) {
                leaders.add(entry.getKey());
            }
        }
        return leaders;
    }

    /** Een party waar alleen de uitnodiger zelf in zit, telt nog niet als party. */
    private boolean inRealParty(UUID player) {
        Party party = partyOf.get(player);
        return party != null && party.size() > 1;
    }

    public AcceptResult accept(UUID target, UUID leader, int maxSize) {
        if (inRealParty(target)) {
            return AcceptResult.ALREADY_IN_PARTY;
        }
        Map<UUID, Invite> map = invites.get(target);
        Invite invite = map == null ? null : map.remove(leader);
        if (invite == null) {
            return AcceptResult.NO_INVITE;
        }
        Party party = parties.get(invite.partyId());
        if (invite.expiresAt() < clock.getAsLong() || party == null) {
            return AcceptResult.EXPIRED;
        }
        if (party.size() >= maxSize) {
            return AcceptResult.FULL;
        }
        Party own = partyOf.get(target);
        if (own != null) {
            // eigen lege party (alleen uitnodigingen verstuurd) opheffen
            Map<UUID, Invite> pending = invites.remove(target);
            leave(target);
            if (pending != null) {
                invites.put(target, pending);
            }
        }
        party.members.add(target);
        partyOf.put(target, party);
        invites.remove(target);
        return AcceptResult.JOINED;
    }

    public void decline(UUID target, UUID leader) {
        Map<UUID, Invite> map = invites.get(target);
        if (map != null) {
            map.remove(leader);
        }
    }

    /**
     * Haalt een speler uit zijn party. Een party van één wordt opgeheven.
     *
     * @return de party zoals die achterbleef (leeg als hij is opgeheven)
     */
    public Optional<Party> leave(UUID player) {
        invites.remove(player);
        Party party = partyOf.remove(player);
        if (party == null) {
            return Optional.empty();
        }
        party.members.remove(player);
        if (party.size() <= 1) {
            for (UUID rest : party.members) {
                partyOf.remove(rest);
            }
            party.members.clear();
            parties.remove(party.id);
            for (Map<UUID, Invite> map : invites.values()) {
                map.values().removeIf(invite -> invite.partyId().equals(party.id));
            }
            return Optional.empty();
        }
        return Optional.of(party);
    }

    /** Alleen de leider kan iemand uit de party zetten. */
    public boolean kick(UUID leader, UUID target) {
        Party party = partyOf.get(leader);
        if (party == null || !party.leader().equals(leader) || leader.equals(target) || !party.members.contains(target)) {
            return false;
        }
        leave(target);
        return true;
    }

    /**
     * Verdeelt spelers in groepjes: partygenoten samen, de rest alleen. Handig om bij
     * de kaartstemming party's bij elkaar te houden.
     */
    public List<List<UUID>> groups(List<UUID> players) {
        Map<String, List<UUID>> byParty = new HashMap<>();
        List<List<UUID>> groups = new ArrayList<>();
        for (UUID player : players) {
            Party party = partyOf.get(player);
            if (party == null) {
                groups.add(List.of(player));
            } else {
                List<UUID> group = byParty.computeIfAbsent(party.id, key -> {
                    List<UUID> created = new ArrayList<>();
                    groups.add(created);
                    return created;
                });
                group.add(player);
            }
        }
        return Collections.unmodifiableList(groups);
    }
}
