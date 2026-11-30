package nl.kingdomserver.hungergames.config;

import nl.kingdomserver.hungergames.loot.LootDefinitions;
import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * Laadt config.yml, messages.yml, loot.yml, kingdoms.yml, ranks.yml en prefixes.yml.
 * Bestands-I/O bij herladen gebeurt async; het toepassen van de nieuwe instellingen gebeurt op de main thread.
 */
public final class ConfigService {

    private static final String CONFIG = "config.yml";
    private static final String MESSAGES = "messages.yml";
    private static final String LOOT = "loot.yml";
    private static final String KINGDOMS = "kingdoms.yml";
    private static final String RANKS = "ranks.yml";
    private static final String PREFIXES = "prefixes.yml";
    private static final String QUESTS = "quests.yml";
    private static final String PROGRESSION = "progression.yml";

    private final JavaPlugin plugin;
    private final Tasks tasks;

    private volatile PluginConfig config;
    private volatile MessagesConfig messages;
    private volatile LootDefinitions loot;

    private record RawFiles(YamlConfiguration config, YamlConfiguration kingdoms, YamlConfiguration ranks,
                            YamlConfiguration prefixes, YamlConfiguration quests, YamlConfiguration progression,
                            YamlConfiguration messages, YamlConfiguration loot,
                            YamlConfiguration messageDefaults, List<String> errors) {
    }

    public ConfigService(JavaPlugin plugin, Tasks tasks) {
        this.plugin = plugin;
        this.tasks = tasks;
    }

    /** Eerste keer laden tijdens het opstarten van de server (synchroon, voordat er spelers zijn). */
    public ConfigIssues loadInitial() {
        saveDefault(CONFIG);
        saveDefault(MESSAGES);
        saveDefault(LOOT);
        saveDefault(KINGDOMS);
        saveDefault(RANKS);
        saveDefault(PREFIXES);
        saveDefault(QUESTS);
        saveDefault(PROGRESSION);
        RawFiles raw = read();
        return apply(raw, true);
    }

    /** Herlaadt alle bestanden. De future voltooit op de main thread. */
    public CompletableFuture<ConfigIssues> reloadAsync() {
        return CompletableFuture.supplyAsync(this::read, tasks.async())
                .thenApplyAsync(raw -> apply(raw, false), tasks.main());
    }

    private void saveDefault(String name) {
        if (!new File(plugin.getDataFolder(), name).exists()) {
            plugin.saveResource(name, false);
        }
    }

    private RawFiles read() {
        List<String> errors = new ArrayList<>();
        YamlConfiguration messageDefaults = loadBundled(MESSAGES);
        return new RawFiles(
                parse(CONFIG, errors),
                parse(KINGDOMS, errors),
                parse(RANKS, errors),
                parse(PREFIXES, errors),
                parse(QUESTS, errors),
                parse(PROGRESSION, errors),
                parse(MESSAGES, errors),
                parse(LOOT, errors),
                messageDefaults,
                errors);
    }

    private YamlConfiguration parse(String name, List<String> errors) {
        File file = new File(plugin.getDataFolder(), name);
        try {
            String text = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(text);
            return yaml;
        } catch (IOException | InvalidConfigurationException ex) {
            errors.add(name + ": " + ex.getMessage());
            return null;
        }
    }

    private YamlConfiguration loadBundled(String name) {
        try (InputStream in = plugin.getResource(name)) {
            if (in == null) {
                return new YamlConfiguration();
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return YamlConfiguration.loadConfiguration(reader);
            }
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Kon standaard " + name + " niet lezen", ex);
            return new YamlConfiguration();
        }
    }

    private ConfigIssues apply(RawFiles raw, boolean initial) {
        ConfigIssues issues = new ConfigIssues(plugin.getLogger());
        for (String error : raw.errors()) {
            issues.warn("yaml", "syntax", error + (initial ? " (standaardwaarden worden gebruikt)" : " (vorige versie blijft actief)"));
        }

        if (raw.config() != null || raw.kingdoms() != null || raw.ranks() != null || raw.prefixes() != null
                || raw.quests() != null || raw.progression() != null || config == null) {
            YamlConfiguration cfgSource = raw.config() != null ? raw.config() : new YamlConfiguration();
            YamlConfiguration kingdomsSource = raw.kingdoms() != null ? raw.kingdoms() : loadBundled(KINGDOMS);
            YamlConfiguration ranksSource = raw.ranks() != null ? raw.ranks() : loadBundled(RANKS);
            YamlConfiguration prefixesSource = raw.prefixes() != null ? raw.prefixes() : loadBundled(PREFIXES);
            YamlConfiguration questsSource = raw.quests() != null ? raw.quests() : loadBundled(QUESTS);
            YamlConfiguration progressionSource = raw.progression() != null ? raw.progression() : loadBundled(PROGRESSION);
            config = PluginConfig.load(cfgSource, kingdomsSource, ranksSource, prefixesSource, questsSource, progressionSource, issues);
        }

        if (raw.messages() != null || messages == null) {
            YamlConfiguration source = raw.messages() != null ? raw.messages() : new YamlConfiguration();
            source.setDefaults(raw.messageDefaults());
            source.options().copyDefaults(true);
            messages = MessagesConfig.load(source);
        }

        if (raw.loot() != null || loot == null) {
            YamlConfiguration source = raw.loot() != null ? raw.loot() : loadBundled(LOOT);
            loot = LootDefinitions.parse(source, issues);
        }

        return issues;
    }

    public PluginConfig config() {
        return config;
    }

    public MessagesConfig messages() {
        return messages;
    }

    public LootDefinitions loot() {
        return loot;
    }
}
