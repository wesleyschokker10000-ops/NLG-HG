package nl.kingdomserver.hungergames.game;

import nl.kingdomserver.hungergames.theme.TimeFormat;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimersTest {

    @Test
    void countdownTicksToZeroAndStays() {
        Countdown countdown = new Countdown();
        countdown.start(3);
        assertEquals(1f, countdown.progress());
        assertEquals(2, countdown.tick());
        assertEquals(1, countdown.tick());
        assertEquals(0, countdown.tick());
        assertEquals(0, countdown.tick());
        assertTrue(countdown.finished());
        assertEquals(0f, countdown.progress());
    }

    @Test
    void countdownOnlyShortens() {
        Countdown countdown = new Countdown();
        countdown.start(60);
        assertTrue(countdown.shortenTo(10));
        assertEquals(10, countdown.remaining());
        assertFalse(countdown.shortenTo(30));
        assertEquals(10, countdown.remaining());
    }

    @Test
    void heraldAnnouncesAtFixedMoments() {
        for (int second : new int[]{60, 30, 10, 5, 4, 3, 2, 1}) {
            assertTrue(Countdown.isAnnouncement(second), String.valueOf(second));
        }
        for (int second : new int[]{59, 25, 11, 6, 0}) {
            assertFalse(Countdown.isAnnouncement(second), String.valueOf(second));
        }
    }

    @Test
    void scheduleFiresEachEventOnceInOrder() {
        EventSchedule schedule = new EventSchedule();
        List<String> fired = new ArrayList<>();
        schedule.add(30, "event.refill", () -> fired.add("refill"));
        schedule.add(10, null, () -> fired.add("aankondiging"));
        schedule.add(20, "event.border", () -> fired.add("muren"));
        schedule.tick(5);
        assertTrue(fired.isEmpty());
        schedule.tick(25);
        assertEquals(List.of("aankondiging", "muren"), fired);
        schedule.tick(25);
        schedule.tick(40);
        assertEquals(List.of("aankondiging", "muren", "refill"), fired);
    }

    @Test
    void scheduleShowsNextVisibleEvent() {
        EventSchedule schedule = new EventSchedule();
        schedule.add(10, null, () -> { });
        schedule.add(50, "event.feast", () -> { });
        Optional<EventSchedule.Upcoming> next = schedule.next(5);
        assertTrue(next.isPresent());
        assertEquals("event.feast", next.get().labelKey());
        assertEquals(45, next.get().secondsLeft());
        schedule.tick(50);
        assertTrue(schedule.next(50).isEmpty());
    }

    @Test
    void eventsAddedDuringTickDoNotBreakIteration() {
        EventSchedule schedule = new EventSchedule();
        List<String> fired = new ArrayList<>();
        schedule.add(1, null, () -> schedule.add(2, null, () -> fired.add("later")));
        schedule.tick(1);
        schedule.tick(2);
        assertEquals(List.of("later"), fired);
    }

    @Test
    void timeFormats() {
        assertEquals("0:05", TimeFormat.clock(5));
        assertEquals("2:00", TimeFormat.clock(120));
        assertEquals("1u 01:01", TimeFormat.clock(3661));
        assertEquals("0:00", TimeFormat.clock(-3));
        assertEquals("1 seconde", TimeFormat.spoken(1));
        assertEquals("45 seconden", TimeFormat.spoken(45));
        assertEquals("1 minuut", TimeFormat.spoken(60));
        assertEquals("5 minuten", TimeFormat.spoken(300));
        assertEquals("1:30", TimeFormat.spoken(90));
    }
}
