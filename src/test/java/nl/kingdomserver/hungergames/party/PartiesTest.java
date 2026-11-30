package nl.kingdomserver.hungergames.party;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PartiesTest {

    private final AtomicLong now = new AtomicLong(1_000);
    private final Parties parties = new Parties(now::get);
    private final UUID henk = UUID.randomUUID();
    private final UUID piet = UUID.randomUUID();
    private final UUID klaas = UUID.randomUUID();
    private final UUID joost = UUID.randomUUID();

    @Test
    void inviteAndAccept() {
        assertEquals(Parties.InviteResult.SENT, parties.invite(henk, piet, 3, 60_000));
        assertEquals(List.of(henk), parties.invitesFor(piet));
        assertEquals(Parties.AcceptResult.JOINED, parties.accept(piet, henk, 3));
        assertTrue(parties.together(henk, piet));
        assertEquals(henk, parties.of(piet).orElseThrow().leader());
        assertEquals(List.of(piet), parties.mates(henk));
    }

    @Test
    void invitesExpire() {
        parties.invite(henk, piet, 3, 60_000);
        now.addAndGet(61_000);
        assertTrue(parties.invitesFor(piet).isEmpty());
        assertEquals(Parties.AcceptResult.EXPIRED, parties.accept(piet, henk, 3));
        assertFalse(parties.together(henk, piet));
    }

    @Test
    void partyHasAMaximum() {
        parties.invite(henk, piet, 2, 60_000);
        parties.accept(piet, henk, 2);
        assertEquals(Parties.InviteResult.FULL, parties.invite(henk, klaas, 2, 60_000));
    }

    @Test
    void onlyTheLeaderInvites() {
        parties.invite(henk, piet, 3, 60_000);
        parties.accept(piet, henk, 3);
        assertEquals(Parties.InviteResult.NOT_LEADER, parties.invite(piet, klaas, 3, 60_000));
        assertEquals(Parties.InviteResult.IN_OTHER_PARTY, parties.invite(klaas, piet, 3, 60_000));
    }

    @Test
    void openInvitesDoNotBlockOthers() {
        // Klaas heeft zelf iemand uitgenodigd, maar mag toch bij Henk
        parties.invite(klaas, joost, 3, 60_000);
        parties.invite(henk, klaas, 3, 60_000);
        assertEquals(Parties.AcceptResult.JOINED, parties.accept(klaas, henk, 3));
        assertTrue(parties.together(henk, klaas));
        assertEquals(Parties.AcceptResult.NO_INVITE, parties.accept(joost, klaas, 3), "Klaas' oude party en uitnodiging zijn opgeruimd");
    }

    @Test
    void leavingDisbandsAPartyOfOne() {
        parties.invite(henk, piet, 3, 60_000);
        parties.accept(piet, henk, 3);
        assertTrue(parties.leave(henk).isEmpty());
        assertTrue(parties.of(piet).isEmpty());
        assertTrue(parties.of(henk).isEmpty());
    }

    @Test
    void leaderLeavesAndTheNextTakesOver() {
        parties.invite(henk, piet, 3, 60_000);
        parties.accept(piet, henk, 3);
        parties.invite(henk, klaas, 3, 60_000);
        parties.accept(klaas, henk, 3);
        assertEquals(piet, parties.leave(henk).orElseThrow().leader());
        assertTrue(parties.together(piet, klaas));
    }

    @Test
    void kickNeedsTheLeader() {
        parties.invite(henk, piet, 3, 60_000);
        parties.accept(piet, henk, 3);
        parties.invite(henk, klaas, 3, 60_000);
        parties.accept(klaas, henk, 3);
        assertFalse(parties.kick(piet, klaas));
        assertTrue(parties.kick(henk, klaas));
        assertFalse(parties.together(henk, klaas));
        assertTrue(parties.together(henk, piet));
    }

    @Test
    void groupsKeepPartiesTogether() {
        parties.invite(henk, klaas, 3, 60_000);
        parties.accept(klaas, henk, 3);
        List<List<UUID>> groups = parties.groups(List.of(henk, piet, klaas, joost));
        assertEquals(3, groups.size());
        assertEquals(List.of(henk, klaas), groups.getFirst());
        assertEquals(List.of(piet), groups.get(1));
    }
}
