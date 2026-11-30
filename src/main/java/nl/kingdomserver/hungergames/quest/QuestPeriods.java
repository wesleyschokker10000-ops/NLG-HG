package nl.kingdomserver.hungergames.quest;

import nl.kingdomserver.hungergames.config.PluginConfig;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Welke opdrachten er vandaag en deze week zijn. Iedereen krijgt dezelfde: de keuze hangt
 * alleen af van de datum. Dagelijkse opdrachten wisselen om middernacht, wekelijkse op maandag.
 */
public final class QuestPeriods {

    private QuestPeriods() {
    }

    public static String dailyKey(LocalDate date) {
        return "d" + date;
    }

    public static String weeklyKey(LocalDate date) {
        return "w" + date.get(IsoFields.WEEK_BASED_YEAR) + "-" + date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    /** Kiest {@code count} opdrachten uit de pool, steeds dezelfde voor dezelfde periode. */
    public static List<PluginConfig.QuestDefinition> pick(List<PluginConfig.QuestDefinition> pool, int count, String period) {
        List<PluginConfig.QuestDefinition> sorted = new ArrayList<>(pool);
        sorted.sort(Comparator.comparing(PluginConfig.QuestDefinition::id));
        Random random = new Random(period.hashCode());
        for (int i = sorted.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            PluginConfig.QuestDefinition swap = sorted.get(i);
            sorted.set(i, sorted.get(j));
            sorted.set(j, swap);
        }
        return List.copyOf(sorted.subList(0, Math.min(count, sorted.size())));
    }

    public static Duration untilDailyReset(ZonedDateTime now) {
        return Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.getZone()));
    }

    public static Duration untilWeeklyReset(ZonedDateTime now) {
        LocalDate monday = now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        return Duration.between(now, monday.atStartOfDay(now.getZone()));
    }
}
