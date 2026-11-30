package nl.kingdomserver.hungergames.progression;

import nl.kingdomserver.hungergames.config.PluginConfig;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgressionTest {

    private static final ZoneId AMS = ZoneId.of("Europe/Amsterdam");

    @Test
    void dailyStreakIncrementsOnConsecutiveDaysAndResetsAfterGap() {
        LocalDate today = LocalDate.of(2026, 12, 5);
        assertEquals(1, DailyStreakService.computeNextStreak(0, "", today));
        assertEquals(4, DailyStreakService.computeNextStreak(3, "2026-12-04", today));
        assertEquals(1, DailyStreakService.computeNextStreak(5, "2026-12-02", today));
        assertEquals(3, DailyStreakService.computeNextStreak(3, "2026-12-05", today));
    }

    @Test
    void levelXpCurveScalesLinearly() {
        assertEquals(100, LevelService.xpNeededFor(1, 100, 40));
        assertEquals(140, LevelService.xpNeededFor(2, 100, 40));
        assertEquals(460, LevelService.xpNeededFor(10, 100, 40));
    }

    @Test
    void doubleWeekendMatchesConfiguredWindow() {
        PluginConfig.DoubleWeekendConfig dw = new PluginConfig.DoubleWeekendConfig(
                true, DayOfWeek.FRIDAY, LocalTime.of(18, 0), DayOfWeek.SUNDAY, LocalTime.of(23, 59), AMS, 2.0, 2.0);
        assertFalse(BoosterService.isDoubleWeekend(ZonedDateTime.of(2026, 12, 4, 17, 59, 0, 0, AMS), dw));
        assertTrue(BoosterService.isDoubleWeekend(ZonedDateTime.of(2026, 12, 4, 18, 0, 0, 0, AMS), dw));
        assertTrue(BoosterService.isDoubleWeekend(ZonedDateTime.of(2026, 12, 5, 14, 0, 0, 0, AMS), dw));
        assertTrue(BoosterService.isDoubleWeekend(ZonedDateTime.of(2026, 12, 6, 23, 59, 0, 0, AMS), dw));
        assertFalse(BoosterService.isDoubleWeekend(ZonedDateTime.of(2026, 12, 7, 12, 0, 0, 0, AMS), dw));
    }
}
