package nl.kingdomserver.hungergames.loot;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeightedPickerTest {

    @Test
    void picksProportionallyToWeight() {
        WeightedPicker<String> picker = new WeightedPicker<String>()
                .add("brood", 70)
                .add("zwaard", 25)
                .add("diamant", 5);
        Map<String, Integer> counts = new HashMap<>();
        Random random = new Random(42);
        int rolls = 100_000;
        for (int i = 0; i < rolls; i++) {
            counts.merge(picker.pick(random), 1, Integer::sum);
        }
        assertEquals(0.70, counts.get("brood") / (double) rolls, 0.01);
        assertEquals(0.25, counts.get("zwaard") / (double) rolls, 0.01);
        assertEquals(0.05, counts.get("diamant") / (double) rolls, 0.005);
    }

    @Test
    void singleEntryIsAlwaysPicked() {
        WeightedPicker<String> picker = new WeightedPicker<String>().add("schild", 3);
        Random random = new Random(1);
        for (int i = 0; i < 100; i++) {
            assertEquals("schild", picker.pick(random));
        }
    }

    @Test
    void rejectsNonPositiveWeights() {
        WeightedPicker<String> picker = new WeightedPicker<>();
        assertThrows(IllegalArgumentException.class, () -> picker.add("niets", 0));
        assertThrows(IllegalArgumentException.class, () -> picker.add("minder", -1));
    }

    @Test
    void emptyPickerCannotPick() {
        WeightedPicker<String> picker = new WeightedPicker<>();
        assertTrue(picker.isEmpty());
        assertThrows(IllegalStateException.class, () -> picker.pick(new Random()));
    }

    @Test
    void tracksTotalWeight() {
        WeightedPicker<Integer> picker = new WeightedPicker<Integer>().add(1, 10).add(2, 15);
        assertEquals(25, picker.totalWeight());
        assertEquals(2, picker.size());
    }
}
