package nl.kingdomserver.hungergames.tournament;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TournamentScheduleTest {

    private static final ZoneId AMS = ZoneId.of("Europe/Amsterdam");

    @Test
    void nextOccurrencePicksSameDayWhenStillInFuture() {
        // Zaterdag 18:00 -> Zaterdag 19:00
        ZonedDateTime now = ZonedDateTime.of(2026, 12, 5, 18, 0, 0, 0, AMS);
        ZonedDateTime next = TournamentSchedule.nextOccurrence(now, DayOfWeek.SATURDAY, LocalTime.of(19, 0));
        assertEquals(ZonedDateTime.of(2026, 12, 5, 19, 0, 0, 0, AMS), next);
    }

    @Test
    void nextOccurrenceRollsToNextWeekWhenAlreadyPassed() {
        // Zaterdag 19:01 -> volgende zaterdag 19:00
        ZonedDateTime now = ZonedDateTime.of(2026, 12, 5, 19, 1, 0, 0, AMS);
        ZonedDateTime next = TournamentSchedule.nextOccurrence(now, DayOfWeek.SATURDAY, LocalTime.of(19, 0));
        assertEquals(ZonedDateTime.of(2026, 12, 12, 19, 0, 0, 0, AMS), next);
    }

    @Test
    void weekKeyAndCountdownFormattingWork() {
        ZonedDateTime saturday = ZonedDateTime.of(2026, 12, 5, 19, 0, 0, 0, AMS);
        assertEquals("2026-W49", TournamentSchedule.weekKey(saturday));
        assertEquals("2d 3u 15m", TournamentSchedule.formatCountdown(Duration.ofDays(2).plusHours(3).plusMinutes(15)));
        assertEquals("4u 5m", TournamentSchedule.formatCountdown(Duration.ofHours(4).plusMinutes(5)));
        assertEquals("12m", TournamentSchedule.formatCountdown(Duration.ofMinutes(12)));
        assertEquals("< 1m", TournamentSchedule.formatCountdown(Duration.ofSeconds(25)));
        assertEquals("Zaterdag 19:00", TournamentSchedule.formatWhen(DayOfWeek.SATURDAY, LocalTime.of(19, 0), AMS));
    }
}
