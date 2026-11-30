package nl.kingdomserver.hungergames.progression;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.entity.Player;

import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Beheert Dubbel Coins & XP Weekend en persoonlijke tijdelijke boosters (bijv. 2x voor 15/30 minuten).
 */
public final class BoosterService {

    public record ActiveBooster(double multiplier, long untilMillis) {
    }

    private final ConfigService config;
    private final Herald herald;
    private final SoundPalette sounds;
    private final Clock clock;
    private final Map<UUID, ActiveBooster> boosters = new ConcurrentHashMap<>();

    public BoosterService(ConfigService config, Herald herald, SoundPalette sounds) {
        this(config, herald, sounds, Clock.systemDefaultZone());
    }

    public BoosterService(ConfigService config, Herald herald, SoundPalette sounds, Clock clock) {
        this.config = config;
        this.herald = herald;
        this.sounds = sounds;
        this.clock = clock;
    }

    /** Is het Dubbel Coins & XP Weekend op dit moment actief? */
    public boolean isDoubleWeekend() {
        PluginConfig.DoubleWeekendConfig dw = config.config().progression().doubleWeekend();
        return isDoubleWeekend(ZonedDateTime.now(clock).withZoneSameInstant(dw.timezone()), dw);
    }

    public static boolean isDoubleWeekend(ZonedDateTime now, PluginConfig.DoubleWeekendConfig dw) {
        if (!dw.enabled()) {
            return false;
        }
        int current = minuteOfWeek(now.getDayOfWeek(), now.toLocalTime());
        int start = minuteOfWeek(dw.startDay(), dw.startTime());
        int end = minuteOfWeek(dw.endDay(), dw.endTime());
        if (start <= end) {
            return current >= start && current <= end;
        }
        return current >= start || current <= end;
    }

    private static int minuteOfWeek(java.time.DayOfWeek day, java.time.LocalTime time) {
        return (day.getValue() - 1) * 1440 + time.getHour() * 60 + time.getMinute();
    }

    /** Activeert of verlengt een persoonlijke 2x booster voor een speler. */
    public void activate(Player player, int minutes, double multiplier) {
        if (minutes <= 0 || multiplier <= 1.0) {
            return;
        }
        long now = clock.millis();
        long addMillis = minutes * 60_000L;
        boosters.compute(player.getUniqueId(), (uuid, old) -> {
            long base = (old != null && old.untilMillis() > now) ? old.untilMillis() : now;
            double best = old != null ? Math.max(old.multiplier(), multiplier) : multiplier;
            return new ActiveBooster(best, base + addMillis);
        });
        herald.send(player, "level.booster-started",
                Placeholder.unparsed("mult", formatMult(multiplier)),
                Placeholder.unparsed("minutes", String.valueOf(minutes)));
        sounds.play(player, SoundPalette.Cue.CROWN);
    }

    public double personalMultiplier(UUID uuid) {
        ActiveBooster booster = boosters.get(uuid);
        if (booster == null) {
            return 1.0;
        }
        if (booster.untilMillis() <= clock.millis()) {
            boosters.remove(uuid);
            return 1.0;
        }
        return booster.multiplier();
    }

    public double coinMultiplier(UUID uuid, double prestigeBonusFactor) {
        double weekend = isDoubleWeekend() ? config.config().progression().doubleWeekend().coinMultiplier() : 1.0;
        return Math.max(weekend, personalMultiplier(uuid)) * prestigeBonusFactor;
    }

    public double xpMultiplier(UUID uuid) {
        double weekend = isDoubleWeekend() ? config.config().progression().doubleWeekend().xpMultiplier() : 1.0;
        return Math.max(weekend, personalMultiplier(uuid));
    }

    public static String formatMult(double value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.format(java.util.Locale.ROOT, "%.2f", value);
    }
}
