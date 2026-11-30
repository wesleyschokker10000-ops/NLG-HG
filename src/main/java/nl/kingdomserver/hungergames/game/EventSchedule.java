package nl.kingdomserver.hungergames.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Gebeurtenissen op vaste momenten na de start (bijvullen, gastmaal, muren, duel).
 * Elke gebeurtenis gaat precies één keer af, ook als er seconden worden overgeslagen.
 */
public final class EventSchedule {

    /** Een gebeurtenis die nog komt, voor scoreboard en bossbar. */
    public record Upcoming(String labelKey, int secondsLeft) {
    }

    private static final class Entry {
        private final int at;
        private final String labelKey;
        private final Runnable action;
        private boolean fired;

        private Entry(int at, String labelKey, Runnable action) {
            this.at = at;
            this.labelKey = labelKey;
            this.action = action;
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    /**
     * @param at       seconden na de start
     * @param labelKey berichtsleutel voor de weergave, of null voor een verborgen gebeurtenis
     */
    public void add(int at, String labelKey, Runnable action) {
        entries.add(new Entry(at, labelKey, action));
        entries.sort(Comparator.comparingInt(entry -> entry.at));
    }

    /** Voert alle gebeurtenissen uit waarvan het moment bereikt is. */
    public void tick(int elapsed) {
        for (Entry entry : List.copyOf(entries)) {
            if (!entry.fired && entry.at <= elapsed) {
                entry.fired = true;
                entry.action.run();
            }
        }
    }

    public Optional<Upcoming> next(int elapsed) {
        for (Entry entry : entries) {
            if (!entry.fired && entry.labelKey != null) {
                return Optional.of(new Upcoming(entry.labelKey, Math.max(0, entry.at - elapsed)));
            }
        }
        return Optional.empty();
    }

    public void clear() {
        entries.clear();
    }

    public int size() {
        return entries.size();
    }
}
