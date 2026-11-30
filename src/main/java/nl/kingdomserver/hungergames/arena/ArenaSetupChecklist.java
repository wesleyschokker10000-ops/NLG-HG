package nl.kingdomserver.hungergames.arena;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Controleert of een arena volledig is ingericht voordat hij geopend mag worden.
 */
public final class ArenaSetupChecklist {

    /** Een ontbrekend onderdeel: berichtsleutel plus placeholders. */
    public record Missing(String messageKey, Map<String, String> placeholders) {
    }

    private ArenaSetupChecklist() {
    }

    public static List<Missing> check(Arena arena, boolean templateExists, boolean lobbySet) {
        List<Missing> missing = new ArrayList<>();
        if (!lobbySet) {
            missing.add(new Missing("checklist.lobby", Map.of()));
        }
        if (!templateExists) {
            missing.add(new Missing("checklist.template", Map.of("template", arena.templateWorld())));
        }
        if (!arena.hasWaitingRoom()) {
            missing.add(new Missing("checklist.waiting", Map.of()));
        }
        if (arena.center() == null) {
            missing.add(new Missing("checklist.center", Map.of()));
        }
        if (arena.minPlayers() < 2 || arena.maxPlayers() < arena.minPlayers()) {
            missing.add(new Missing("checklist.players", Map.of(
                    "min", String.valueOf(arena.minPlayers()),
                    "max", String.valueOf(arena.maxPlayers()))));
        }
        if (arena.spawns().size() < arena.maxPlayers()) {
            missing.add(new Missing("checklist.spawns", Map.of(
                    "count", String.valueOf(arena.spawns().size()),
                    "max", String.valueOf(arena.maxPlayers()))));
        }
        if (arena.deathmatchSpawns().isEmpty()) {
            missing.add(new Missing("checklist.deathmatch", Map.of()));
        }
        if (arena.chests().isEmpty()) {
            missing.add(new Missing("checklist.chests", Map.of()));
        }
        if (arena.borderSize() < 10) {
            missing.add(new Missing("checklist.border", Map.of()));
        }
        return missing;
    }
}
