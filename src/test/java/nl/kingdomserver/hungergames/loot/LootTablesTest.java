package nl.kingdomserver.hungergames.loot;

import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LootTablesTest {

    private ServerMock server;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private static LootTables tables(int minRolls, int maxRolls) {
        WeightedPicker<LootTables.CompiledEntry> picker = new WeightedPicker<LootTables.CompiledEntry>()
                .add(new LootTables.CompiledEntry(new ItemStack(Material.BREAD), 1, 3, List.of()), 3)
                .add(new LootTables.CompiledEntry(new ItemStack(Material.STONE_SWORD), 1, 1, List.of()), 1);
        return new LootTables(Map.of("tier1", new LootTables.CompiledTier("tier1", minRolls, maxRolls, picker)));
    }

    @Test
    void rollsBetweenMinAndMaxItems() {
        LootTables tables = tables(3, 5);
        Random random = new Random(5);
        for (int i = 0; i < 200; i++) {
            int size = tables.roll("tier1", random).size();
            assertTrue(size >= 3 && size <= 5, "aantal " + size);
        }
    }

    @Test
    void amountsStayWithinRange() {
        LootTables tables = tables(10, 10);
        Random random = new Random(9);
        for (int round = 0; round < 50; round++) {
            for (ItemStack item : tables.roll("tier1", random)) {
                if (item.getType() == Material.BREAD) {
                    assertTrue(item.getAmount() >= 1 && item.getAmount() <= 3, "brood " + item.getAmount());
                } else {
                    assertEquals(1, item.getAmount());
                }
            }
        }
    }

    @Test
    void fillSpreadsItemsOverRandomSlots() {
        LootTables tables = tables(4, 4);
        Set<Integer> usedSlots = new HashSet<>();
        Random random = new Random(21);
        for (int round = 0; round < 20; round++) {
            Inventory chest = server.createInventory(null, 27);
            chest.setItem(0, new ItemStack(Material.DIRT));
            tables.fill(chest, "tier1", random);
            int filled = 0;
            for (int slot = 0; slot < chest.getSize(); slot++) {
                ItemStack item = chest.getItem(slot);
                if (item != null && !item.getType().isAir()) {
                    assertTrue(item.getType() != Material.DIRT, "oude inhoud moet weg zijn");
                    filled++;
                    usedSlots.add(slot);
                }
            }
            assertEquals(4, filled);
        }
        assertTrue(usedSlots.size() > 15, "items moeten over veel verschillende vakjes verspreid worden: " + usedSlots.size());
    }

    @Test
    void unknownTierGivesNothing() {
        assertTrue(tables(1, 1).roll("bestaat-niet", new Random()).isEmpty());
        assertTrue(LootTables.EMPTY.tierNames().isEmpty());
    }
}
