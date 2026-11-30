package nl.kingdomserver.hungergames.arena;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArenaSetupChecklistTest {

    private static List<String> keys(Arena arena, boolean template, boolean lobby) {
        return ArenaSetupChecklist.check(arena, template, lobby).stream().map(ArenaSetupChecklist.Missing::messageKey).toList();
    }

    @Test
    void newArenaListsEverythingThatIsMissing() {
        Arena arena = new Arena("bos", "hg_bos");
        assertEquals(List.of("checklist.lobby", "checklist.template", "checklist.waiting", "checklist.center",
                "checklist.spawns", "checklist.deathmatch", "checklist.chests"), keys(arena, false, false));
    }

    @Test
    void completeArenaPasses() {
        Arena arena = new Arena("bos", "hg_bos");
        arena.players(2, 4);
        arena.waitingRoom("world", new ArenaPoint(0, 64, 0, 0, 0));
        arena.center(new ArenaPoint(0, 70, 0, 0, 0));
        for (int i = 0; i < 4; i++) {
            arena.addSpawn(new ArenaPoint(i * 3, 70, 10, 0, 0));
        }
        arena.addDeathmatchSpawn(new ArenaPoint(5, 70, 5, 0, 0));
        arena.chest(new BlockPos(1, 70, 1), "schatkamer");
        assertTrue(keys(arena, true, true).isEmpty());
    }

    @Test
    void needsAPedestalForEveryPlayer() {
        Arena arena = new Arena("bos", "hg_bos");
        arena.players(2, 8);
        arena.addSpawn(new ArenaPoint(0, 70, 0, 0, 0));
        ArenaSetupChecklist.Missing spawns = ArenaSetupChecklist.check(arena, true, true).stream()
                .filter(missing -> missing.messageKey().equals("checklist.spawns")).findFirst().orElseThrow();
        assertEquals("1", spawns.placeholders().get("count"));
        assertEquals("8", spawns.placeholders().get("max"));
    }

    @Test
    void pointsFaceTheCenter() {
        ArenaPoint spawn = new ArenaPoint(0, 64, -10, 0, 0);
        assertEquals(0f, spawn.facing(new ArenaPoint(0, 64, 0, 0, 0)).yaw(), 0.01f, "naar het zuiden (+z) is yaw 0");
        ArenaPoint east = new ArenaPoint(-10, 64, 0, 0, 0);
        assertEquals(-90f, east.facing(new ArenaPoint(0, 64, 0, 0, 0)).yaw(), 0.01f, "naar het oosten (+x) is yaw -90");
    }

    @Test
    void blockPositionsSurviveSerialization() {
        BlockPos pos = new BlockPos(-12, 64, 300);
        assertEquals(pos, BlockPos.parse(pos.serialize()));
        ArenaPoint point = new ArenaPoint(1.5, 64, -2.25, 90f, 10f);
        assertEquals(point, ArenaPoint.deserialize(point.serialize()));
    }
}
