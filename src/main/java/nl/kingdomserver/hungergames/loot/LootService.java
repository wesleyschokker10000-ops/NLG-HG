package nl.kingdomserver.hungergames.loot;

import nl.kingdomserver.hungergames.config.ConfigIssues;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Compileert loot.yml tegen de registries van de server en houdt de actuele tabellen bij.
 */
public final class LootService {

    private final ItemFactory items;
    private volatile LootTables current = LootTables.EMPTY;

    public LootService(ItemFactory items) {
        this.items = items;
    }

    /** Main thread: registries worden geraadpleegd. */
    public void compile(LootDefinitions definitions, ConfigIssues issues) {
        Map<String, LootTables.CompiledTier> compiled = new LinkedHashMap<>();
        for (LootDefinitions.Tier tier : definitions.tiers().values()) {
            WeightedPicker<LootTables.CompiledEntry> picker = new WeightedPicker<>();
            for (LootDefinitions.Entry entry : tier.entries()) {
                LootTables.CompiledEntry result = items.compile(entry, issues);
                if (result != null) {
                    picker.add(result, entry.weight());
                }
            }
            compiled.put(tier.name(), new LootTables.CompiledTier(tier.name(), tier.minRolls(), tier.maxRolls(), picker));
        }
        this.current = new LootTables(compiled);
    }

    public LootTables current() {
        return current;
    }
}
