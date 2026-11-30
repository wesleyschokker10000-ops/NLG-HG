package nl.kingdomserver.hungergames.quest;

import nl.kingdomserver.hungergames.config.PluginConfig;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestPeriodsTest {

    private static List<PluginConfig.QuestDefinition> pool(int size) {
        List<PluginConfig.QuestDefinition> list = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            list.add(new PluginConfig.QuestDefinition("q" + i, PluginConfig.QuestType.KILLS, 1, 10, 20, 30, "Opdracht " + i, ""));
        }
        return list;
    }

    @Test
    void keys() {
        assertEquals("d2026-10-26", QuestPeriods.dailyKey(LocalDate.of(2026, 10, 26)));
        assertEquals("w2026-44", QuestPeriods.weeklyKey(LocalDate.of(2026, 10, 26)));
        // zondag hoort nog bij dezelfde ISO-week als de maandag ervoor
        assertEquals(QuestPeriods.weeklyKey(LocalDate.of(2026, 10, 26)), QuestPeriods.weeklyKey(LocalDate.of(2026, 11, 1)));
    }

    @Test
    void sameDaySamePick() {
        List<PluginConfig.QuestDefinition> pool = pool(7);
        List<PluginConfig.QuestDefinition> reversed = new ArrayList<>(pool);
        java.util.Collections.reverse(reversed);
        assertEquals(QuestPeriods.pick(pool, 3, "d2026-10-26"), QuestPeriods.pick(reversed, 3, "d2026-10-26"),
                "de volgorde in de config maakt niet uit");
        assertEquals(3, new HashSet<>(QuestPeriods.pick(pool, 3, "d2026-10-26")).size());
    }

    @Test
    void daysDiffer() {
        List<PluginConfig.QuestDefinition> pool = pool(7);
        boolean different = false;
        for (int day = 1; day < 10 && !different; day++) {
            different = !QuestPeriods.pick(pool, 3, "d2026-10-" + (10 + day)).equals(QuestPeriods.pick(pool, 3, "d2026-10-10"));
        }
        assertTrue(different, "niet elke dag dezelfde opdrachten");
    }

    @Test
    void neverMoreThanThePool() {
        assertEquals(2, QuestPeriods.pick(pool(2), 5, "x").size());
        assertTrue(QuestPeriods.pick(pool(0), 3, "x").isEmpty());
    }

    @Test
    void resetTimes() {
        ZonedDateTime sunday = ZonedDateTime.of(2026, 11, 1, 23, 0, 0, 0, ZoneId.of("Europe/Amsterdam"));
        assertEquals(Duration.ofHours(1), QuestPeriods.untilDailyReset(sunday));
        assertEquals(Duration.ofHours(1), QuestPeriods.untilWeeklyReset(sunday));
        ZonedDateTime monday = sunday.plusHours(2);
        assertNotEquals(Duration.ofHours(1), QuestPeriods.untilWeeklyReset(monday));
    }
}
