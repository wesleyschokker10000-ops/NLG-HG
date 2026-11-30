package nl.kingdomserver.hungergames.game;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Bewaakt de toegestane overgangen tussen fases. Elke overgang gaat via {@link #transition}.
 */
public final class StateMachine {

    private static final Map<GameState, Set<GameState>> ALLOWED = new EnumMap<>(GameState.class);

    static {
        ALLOWED.put(GameState.WAITING, EnumSet.of(GameState.STARTING, GameState.RESETTING));
        ALLOWED.put(GameState.STARTING, EnumSet.of(GameState.WAITING, GameState.PREGAME, GameState.RESETTING));
        ALLOWED.put(GameState.PREGAME, EnumSet.of(GameState.GRACE, GameState.ENDING, GameState.RESETTING));
        ALLOWED.put(GameState.GRACE, EnumSet.of(GameState.ACTIVE, GameState.ENDING, GameState.RESETTING));
        ALLOWED.put(GameState.ACTIVE, EnumSet.of(GameState.DEATHMATCH, GameState.ENDING, GameState.RESETTING));
        ALLOWED.put(GameState.DEATHMATCH, EnumSet.of(GameState.ENDING, GameState.RESETTING));
        ALLOWED.put(GameState.ENDING, EnumSet.of(GameState.RESETTING));
        ALLOWED.put(GameState.RESETTING, EnumSet.of(GameState.WAITING));
    }

    private final List<BiConsumer<GameState, GameState>> listeners = new ArrayList<>();
    private GameState current = GameState.WAITING;

    public GameState current() {
        return current;
    }

    public static boolean isAllowed(GameState from, GameState to) {
        return ALLOWED.get(from).contains(to);
    }

    public boolean canTransition(GameState to) {
        return isAllowed(current, to);
    }

    /** Luistert naar overgangen (van, naar). Wordt aangeroepen nadat de nieuwe fase actief is. */
    public void onTransition(BiConsumer<GameState, GameState> listener) {
        listeners.add(listener);
    }

    public void transition(GameState to) {
        if (!canTransition(to)) {
            throw new IllegalStateException("Ongeldige overgang " + current + " -> " + to);
        }
        GameState from = current;
        current = to;
        for (BiConsumer<GameState, GameState> listener : listeners) {
            listener.accept(from, to);
        }
    }
}
