package nl.kingdomserver.hungergames.tournament;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;

/**
 * Pure tijdberekening voor het automatische wekelijkse toernooi.
 */
public final class TournamentSchedule {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private TournamentSchedule() {
    }

    /** Het eerstvolgende geplande tijdstip (gelijk aan of na {@code now}). */
    public static ZonedDateTime nextOccurrence(ZonedDateTime now, DayOfWeek day, LocalTime time) {
        ZonedDateTime candidate = now.with(TemporalAdjusters.nextOrSame(day))
                .withHour(time.getHour())
                .withMinute(time.getMinute())
                .withSecond(0)
                .withNano(0);
        if (candidate.isBefore(now)) {
            candidate = candidate.plusWeeks(1);
        }
        return candidate;
    }

    /** Het geplande tijdstip van deze week (kan al in het verleden liggen als het moment net gepasseerd is). */
    public static ZonedDateTime thisWeekOccurrence(ZonedDateTime now, DayOfWeek day, LocalTime time) {
        ZonedDateTime monday = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .withHour(time.getHour())
                .withMinute(time.getMinute())
                .withSecond(0)
                .withNano(0);
        return monday.plusDays(day.getValue() - 1L);
    }

    /** Unieke sleutel voor een ISO-week, bijv. "2026-W49". */
    public static String weekKey(ZonedDateTime dateTime) {
        int weekYear = dateTime.get(IsoFields.WEEK_BASED_YEAR);
        int week = dateTime.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        return String.format("%04d-W%02d", weekYear, week);
    }

    /** Korte Nederlandse afteltijd, bijv. "3d 4u 12m", "2u 15m", "18m" of "< 1m". */
    public static String formatCountdown(Duration duration) {
        long seconds = Math.max(0, duration.getSeconds());
        long days = seconds / 86_400;
        long hours = (seconds % 86_400) / 3600;
        long minutes = (seconds % 3600) / 60;
        if (days > 0) {
            return days + "d " + hours + "u " + minutes + "m";
        }
        if (hours > 0) {
            return hours + "u " + minutes + "m";
        }
        if (minutes > 0) {
            return minutes + "m";
        }
        return "< 1m";
    }

    /** Leesbare weekdag + tijd in het Nederlands, bijv. "Zaterdag 19:00". */
    public static String formatWhen(DayOfWeek day, LocalTime time, ZoneId zone) {
        String dayName = switch (day) {
            case MONDAY -> "Maandag";
            case TUESDAY -> "Dinsdag";
            case WEDNESDAY -> "Woensdag";
            case THURSDAY -> "Donderdag";
            case FRIDAY -> "Vrijdag";
            case SATURDAY -> "Zaterdag";
            case SUNDAY -> "Zondag";
        };
        return dayName + " " + time.format(TIME_FORMAT);
    }
}
