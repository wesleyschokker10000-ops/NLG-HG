package nl.kingdomserver.hungergames.loot;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Kiest willekeurig een element, met kans evenredig aan het gewicht.
 */
public final class WeightedPicker<T> {

    private final List<T> values = new ArrayList<>();
    private final List<Long> cumulative = new ArrayList<>();
    private long total;

    public WeightedPicker<T> add(T value, int weight) {
        if (weight <= 0) {
            throw new IllegalArgumentException("Gewicht moet groter dan 0 zijn");
        }
        total += weight;
        values.add(value);
        cumulative.add(total);
        return this;
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    public int size() {
        return values.size();
    }

    public long totalWeight() {
        return total;
    }

    public T pick(RandomGenerator random) {
        if (values.isEmpty()) {
            throw new IllegalStateException("Geen items om uit te kiezen");
        }
        long roll = random.nextLong(total);
        int low = 0;
        int high = cumulative.size() - 1;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (cumulative.get(mid) > roll) {
                high = mid;
            } else {
                low = mid + 1;
            }
        }
        return values.get(low);
    }
}
