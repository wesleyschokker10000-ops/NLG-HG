package nl.kingdomserver.hungergames.config;

import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * Bewaart de lobby van het Kasteel in locations.yml (los van config.yml,
 * zodat het commentaar in config.yml nooit overschreven wordt).
 */
public final class LocationsStore {

    private final Plugin plugin;
    private final Tasks tasks;
    private final File file;

    private String lobbyWorld;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;

    public LocationsStore(Plugin plugin, Tasks tasks) {
        this.plugin = plugin;
        this.tasks = tasks;
        this.file = new File(plugin.getDataFolder(), "locations.yml");
    }

    public void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file.toPath(), StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException ex) {
            plugin.getLogger().log(Level.WARNING, "Kon locations.yml niet lezen; lobby is niet ingesteld.", ex);
            return;
        }
        if (yaml.isString("lobby.world")) {
            lobbyWorld = yaml.getString("lobby.world");
            x = yaml.getDouble("lobby.x");
            y = yaml.getDouble("lobby.y");
            z = yaml.getDouble("lobby.z");
            yaw = (float) yaml.getDouble("lobby.yaw");
            pitch = (float) yaml.getDouble("lobby.pitch");
        }
    }

    public boolean hasLobby() {
        return lobbyWorld != null;
    }

    /** De lobby, of null als die niet is ingesteld of de wereld niet geladen is. */
    public Location lobby() {
        if (lobbyWorld == null) {
            return null;
        }
        World world = Bukkit.getWorld(lobbyWorld);
        return world == null ? null : new Location(world, x, y, z, yaw, pitch);
    }

    public CompletableFuture<Void> setLobby(Location location) {
        lobbyWorld = location.getWorld().getName();
        x = location.getX();
        y = location.getY();
        z = location.getZ();
        yaw = location.getYaw();
        pitch = location.getPitch();
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("lobby.world", lobbyWorld);
        yaml.set("lobby.x", x);
        yaml.set("lobby.y", y);
        yaml.set("lobby.z", z);
        yaml.set("lobby.yaw", yaw);
        yaml.set("lobby.pitch", pitch);
        String content = yaml.saveToString();
        return CompletableFuture.runAsync(() -> {
            try {
                Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Kon locations.yml niet opslaan", ex);
            }
        }, tasks.async());
    }
}
