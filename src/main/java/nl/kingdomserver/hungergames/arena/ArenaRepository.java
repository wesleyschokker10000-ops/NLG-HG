package nl.kingdomserver.hungergames.arena;

import nl.kingdomserver.hungergames.config.ConfigIssues;
import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * Leest en schrijft arenas/&lt;naam&gt;.yml. Schrijven gebeurt altijd async.
 */
public final class ArenaRepository {

    private final Plugin plugin;
    private final Tasks tasks;
    private final File directory;

    public ArenaRepository(Plugin plugin, Tasks tasks) {
        this.plugin = plugin;
        this.tasks = tasks;
        this.directory = new File(plugin.getDataFolder(), "arenas");
    }

    /** Leest alle arenabestanden als tekst (mag async). */
    public Map<String, String> readAllRaw() {
        Map<String, String> raw = new LinkedHashMap<>();
        File[] files = directory.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) {
            return raw;
        }
        for (File file : files) {
            String name = file.getName().substring(0, file.getName().length() - 4).toLowerCase(Locale.ROOT);
            try {
                raw.put(name, Files.readString(file.toPath(), StandardCharsets.UTF_8));
            } catch (IOException ex) {
                plugin.getLogger().log(Level.WARNING, "Kon arena-bestand " + file.getName() + " niet lezen", ex);
            }
        }
        return raw;
    }

    public CompletableFuture<Map<String, String>> readAllRawAsync() {
        return CompletableFuture.supplyAsync(this::readAllRaw, tasks.async());
    }

    /** Zet ruwe tekst om naar arena's; ongeldige bestanden worden gemeld en overgeslagen. */
    public Map<String, Arena> parseAll(Map<String, String> raw, ConfigIssues issues) {
        Map<String, Arena> arenas = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : raw.entrySet()) {
            String name = entry.getKey();
            String file = "arenas/" + name + ".yml";
            if (!Arena.NAME.matcher(name).matches()) {
                issues.warn(file, "naam", "ongeldige arenanaam; bestand wordt overgeslagen.");
                continue;
            }
            YamlConfiguration yaml = new YamlConfiguration();
            try {
                yaml.loadFromString(entry.getValue());
            } catch (InvalidConfigurationException ex) {
                issues.warn(file, "syntax", ex.getMessage());
                continue;
            }
            Arena arena = parse(name, yaml, file, issues);
            if (arena != null) {
                arenas.put(name, arena);
            }
        }
        return arenas;
    }

    private Arena parse(String name, YamlConfiguration yaml, String file, ConfigIssues issues) {
        String template = yaml.getString("template");
        if (template == null || template.isBlank()) {
            issues.warn(file, "template", "ontbreekt; arena wordt overgeslagen.");
            return null;
        }
        Arena arena = new Arena(name, template);
        int min = yaml.getInt("min-players", 2);
        int max = yaml.getInt("max-players", 12);
        if (min < 2 || max < min) {
            issues.warn(file, "min-players", "ongeldig (min " + min + ", max " + max + "); 2 en 12 worden gebruikt.");
            min = 2;
            max = Math.max(12, min);
        }
        arena.players(min, max);
        int border = yaml.getInt("border-size", 300);
        if (border < 10) {
            issues.warn(file, "border-size", "moet minstens 10 zijn; 300 wordt gebruikt.");
            border = 300;
        }
        arena.borderSize(border);
        try {
            if (yaml.isConfigurationSection("waiting")) {
                String world = yaml.getString("waiting.world");
                Map<String, Object> values = yaml.getConfigurationSection("waiting").getValues(false);
                if (world != null) {
                    arena.waitingRoom(world, ArenaPoint.deserialize(values));
                }
            }
            if (yaml.isConfigurationSection("center")) {
                arena.center(ArenaPoint.deserialize(yaml.getConfigurationSection("center").getValues(false)));
            }
            for (Map<?, ?> map : yaml.getMapList("spawns")) {
                arena.addSpawn(ArenaPoint.deserialize(map));
            }
            for (Map<?, ?> map : yaml.getMapList("deathmatch")) {
                arena.addDeathmatchSpawn(ArenaPoint.deserialize(map));
            }
        } catch (IllegalArgumentException ex) {
            issues.warn(file, "posities", "ongeldige positie: " + ex.getMessage() + "; arena wordt overgeslagen.");
            return null;
        }
        for (String rawChest : yaml.getStringList("chests")) {
            int split = rawChest.lastIndexOf(':');
            try {
                BlockPos pos = BlockPos.parse(split < 0 ? rawChest : rawChest.substring(0, split));
                String tier = split < 0 ? "tier1" : rawChest.substring(split + 1).trim().toLowerCase(Locale.ROOT);
                arena.chest(pos, tier);
            } catch (IllegalArgumentException ex) {
                issues.warn(file, "chests", "ongeldige kist '" + rawChest + "' wordt overgeslagen.");
            }
        }
        arena.enabled(yaml.getBoolean("enabled", false));
        return arena;
    }

    public CompletableFuture<Void> save(Arena arena) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("template", arena.templateWorld());
        yaml.set("enabled", arena.enabled());
        yaml.set("min-players", arena.minPlayers());
        yaml.set("max-players", arena.maxPlayers());
        yaml.set("border-size", arena.borderSize());
        if (arena.hasWaitingRoom()) {
            Map<String, Object> waiting = new LinkedHashMap<>();
            waiting.put("world", arena.waitingWorld());
            waiting.putAll(arena.waitingPoint().serialize());
            yaml.createSection("waiting", waiting);
        }
        if (arena.center() != null) {
            yaml.createSection("center", arena.center().serialize());
        }
        List<Map<String, Object>> spawns = new ArrayList<>();
        arena.spawns().forEach(point -> spawns.add(point.serialize()));
        yaml.set("spawns", spawns);
        List<Map<String, Object>> deathmatch = new ArrayList<>();
        arena.deathmatchSpawns().forEach(point -> deathmatch.add(point.serialize()));
        yaml.set("deathmatch", deathmatch);
        List<String> chests = new ArrayList<>();
        arena.chests().forEach((pos, tier) -> chests.add(pos.serialize() + ":" + tier));
        yaml.set("chests", chests);
        String content = yaml.saveToString();
        File file = new File(directory, arena.name() + ".yml");
        return CompletableFuture.runAsync(() -> {
            try {
                Files.createDirectories(directory.toPath());
                Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Kon arena " + arena.name() + " niet opslaan", ex);
            }
        }, tasks.async());
    }

    public CompletableFuture<Void> delete(String name) {
        File file = new File(directory, name + ".yml");
        return CompletableFuture.runAsync(() -> {
            try {
                Files.deleteIfExists(file.toPath());
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Kon arena-bestand " + name + " niet verwijderen", ex);
            }
        }, tasks.async());
    }
}
