package nl.kingdomserver.hungergames.game;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StateMachineTest {

    @Test
    void startsWaiting() {
        assertEquals(GameState.WAITING, new StateMachine().current());
    }

    @Test
    void followsTheFullTournamentCycle() {
        StateMachine machine = new StateMachine();
        GameState[] cycle = {GameState.STARTING, GameState.PREGAME, GameState.GRACE, GameState.ACTIVE,
                GameState.DEATHMATCH, GameState.ENDING, GameState.RESETTING, GameState.WAITING};
        for (GameState next : cycle) {
            machine.transition(next);
            assertEquals(next, machine.current());
        }
    }

    @Test
    void countdownCanBeCancelled() {
        StateMachine machine = new StateMachine();
        machine.transition(GameState.STARTING);
        machine.transition(GameState.WAITING);
        assertEquals(GameState.WAITING, machine.current());
    }

    @Test
    void victoryCanEndTheGameFromEveryFightPhase() {
        for (GameState phase : List.of(GameState.PREGAME, GameState.GRACE, GameState.ACTIVE, GameState.DEATHMATCH)) {
            assertTrue(StateMachine.isAllowed(phase, GameState.ENDING), phase + " -> ENDING");
        }
    }

    @Test
    void staffCanStopFromEveryStateExceptResetting() {
        for (GameState state : GameState.values()) {
            if (state != GameState.RESETTING) {
                assertTrue(StateMachine.isAllowed(state, GameState.RESETTING), state + " -> RESETTING");
            }
        }
        assertFalse(StateMachine.isAllowed(GameState.RESETTING, GameState.RESETTING));
    }

    @Test
    void rejectsSkippingPhases() {
        StateMachine machine = new StateMachine();
        assertThrows(IllegalStateException.class, () -> machine.transition(GameState.ACTIVE));
        assertEquals(GameState.WAITING, machine.current());
        assertFalse(StateMachine.isAllowed(GameState.ENDING, GameState.WAITING));
        assertFalse(StateMachine.isAllowed(GameState.DEATHMATCH, GameState.ACTIVE));
        assertFalse(StateMachine.isAllowed(GameState.GRACE, GameState.PREGAME));
    }

    @Test
    void notifiesListenersAfterTheChange() {
        StateMachine machine = new StateMachine();
        List<String> seen = new ArrayList<>();
        machine.onTransition((from, to) -> seen.add(from + ">" + to + "@" + machine.current()));
        machine.transition(GameState.STARTING);
        assertEquals(List.of("WAITING>STARTING@STARTING"), seen);
    }

    @Test
    void lobbyAndGameFlags() {
        assertTrue(GameState.WAITING.isLobby());
        assertTrue(GameState.STARTING.isLobby());
        assertFalse(GameState.PREGAME.isLobby());
        assertTrue(GameState.PREGAME.isInGame());
        assertTrue(GameState.DEATHMATCH.isInGame());
        assertFalse(GameState.ENDING.isInGame());
        assertEquals("state.deathmatch", GameState.DEATHMATCH.messageKey());
    }
}
