package nl.kingdomserver.hungergames.loot;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemEnchantments;
import nl.kingdomserver.hungergames.arena.BlockPos;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Gecompileerde, onveranderlijke loottabellen. Een toernooi houdt de versie vast
 * waarmee het begon.
 */
public final class LootTables {

    public record CompiledEnchant(Enchantment enchantment, int level, double chance) {
    }

    public record CompiledEntry(ItemStack template, int minAmount, int maxAmount, List<CompiledEnchant> enchantments) {
    }

    public record CompiledTier(String name, int minRolls, int maxRolls, WeightedPicker<CompiledEntry> picker) {
    }

    public static final LootTables EMPTY = new LootTables(Map.of());

    private final Map<String, CompiledTier> tiers;

    public LootTables(Map<String, CompiledTier> tiers) {
        this.tiers = Collections.unmodifiableMap(tiers);
    }

    public Set<String> tierNames() {
        return tiers.keySet();
    }

    public boolean hasTier(String tier) {
        return tiers.containsKey(tier);
    }

    /** Trekt willekeurige items uit een tier. */
    public List<ItemStack> roll(String tierName, RandomGenerator random) {
        CompiledTier tier = tiers.get(tierName);
        if (tier == null || tier.picker().isEmpty()) {
            return List.of();
        }
        int rolls = between(tier.minRolls(), tier.maxRolls(), random);
        List<ItemStack> result = new ArrayList<>(rolls);
        for (int i = 0; i < rolls; i++) {
            result.add(create(tier.picker().pick(random), random));
        }
        return result;
    }

    private static int between(int min, int max, RandomGenerator random) {
        return max > min ? min + random.nextInt(max - min + 1) : min;
    }

    private static ItemStack create(CompiledEntry entry, RandomGenerator random) {
        ItemStack item = entry.template().clone();
        item.setAmount(Math.max(1, between(entry.minAmount(), entry.maxAmount(), random)));
        Map<Enchantment, Integer> rolled = new HashMap<>();
        for (CompiledEnchant enchant : entry.enchantments()) {
            if (random.nextDouble() < enchant.chance()) {
                rolled.put(enchant.enchantment(), enchant.level());
            }
        }
        if (!rolled.isEmpty()) {
            item.setData(DataComponentTypes.ENCHANTMENTS, ItemEnchantments.itemEnchantments(rolled, true));
        }
        return item;
    }

    /** Leegt de inventory en verspreidt nieuwe items over willekeurige vakjes. */
    public void fill(Inventory inventory, String tier, RandomGenerator random) {
        inventory.clear();
        List<ItemStack> loot = roll(tier, random);
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < inventory.getSize(); i++) {
            slots.add(i);
        }
        for (int i = slots.size() - 1; i > 0; i--) {
            Collections.swap(slots, i, random.nextInt(i + 1));
        }
        for (int i = 0; i < loot.size() && i < slots.size(); i++) {
            inventory.setItem(slots.get(i), loot.get(i));
        }
    }

    /**
     * Vult alle opgegeven kisten in een wereld. Tonnen worden overgeslagen.
     *
     * @return aantal gevulde kisten
     */
    public int fillChests(World world, Map<BlockPos, String> chests, RandomGenerator random) {
        int filled = 0;
        for (Map.Entry<BlockPos, String> chest : chests.entrySet()) {
            BlockState state = chest.getKey().toBlock(world).getState(false);
            if (state instanceof Chest container) {
                fill(container.getBlockInventory(), chest.getValue(), random);
                filled++;
            }
        }
        return filled;
    }
}
