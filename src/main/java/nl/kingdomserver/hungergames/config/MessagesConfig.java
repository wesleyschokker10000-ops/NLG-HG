package nl.kingdomserver.hungergames.config;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Alle teksten uit messages.yml, platgeslagen naar sleutels zoals {@code join.joined}.
 */
public final class MessagesConfig {

    private final Map<String, String> strings;
    private final Map<String, List<String>> lists;

    private MessagesConfig(Map<String, String> strings, Map<String, List<String>> lists) {
        this.strings = Collections.unmodifiableMap(strings);
        this.lists = Collections.unmodifiableMap(lists);
    }

    public static MessagesConfig load(ConfigurationSection root) {
        Map<String, String> strings = new HashMap<>();
        Map<String, List<String>> lists = new HashMap<>();
        for (String key : root.getKeys(true)) {
            if (root.isConfigurationSection(key)) {
                continue;
            }
            if (root.isList(key)) {
                lists.put(key, List.copyOf(root.getStringList(key)));
            } else {
                Object value = root.get(key);
                strings.put(key, value == null ? "" : String.valueOf(value));
            }
        }
        return new MessagesConfig(strings, lists);
    }

    public static MessagesConfig of(Map<String, String> strings, Map<String, List<String>> lists) {
        return new MessagesConfig(new HashMap<>(strings), new HashMap<>(lists));
    }

    public String string(String key) {
        return strings.get(key);
    }

    public List<String> list(String key) {
        return lists.get(key);
    }

    public boolean has(String key) {
        return strings.containsKey(key) || lists.containsKey(key);
    }
}
