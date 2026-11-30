package nl.kingdomserver.hungergames.ui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.util.Tasks;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Level;

/**
 * Klikbare toegangsborden in de lobby. Een bord met "[Toernooi]" op de eerste regel
 * en de arenanaam op de tweede wordt automatisch een toegangsbord.
 */
public final class SignService {

    public record SignLocation(String world, int x, int y, int z) {
        public static SignLocation of(Block block) {
            return new SignLocation(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        }

        String serialize() {
            return world + "," + x + "," + y + "," + z;
        }
    }

    private final Plugin plugin;
    private final Tasks tasks;
    private final Herald herald;
    private final File file;
    private final Map<SignLocation, String> signs = new LinkedHashMap<>();
    private final Map<String, List<Component>> lastText = new HashMap<>();

    public SignService(Plugin plugin, Tasks tasks, Herald herald) {
        this.plugin = plugin;
        this.tasks = tasks;
        this.herald = herald;
        this.file = new File(plugin.getDataFolder(), "signs.yml");
    }

    public void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file.toPath(), StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException ex) {
            plugin.getLogger().log(Level.WARNING, "Kon signs.yml niet lezen", ex);
            return;
        }
        for (String raw : yaml.getStringList("signs")) {
            String[] parts = raw.split(",");
            if (parts.length != 5) {
                plugin.getLogger().warning("Ongeldig bord in signs.yml: " + raw);
                continue;
            }
            try {
                signs.put(new SignLocation(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3])), parts[4]);
            } catch (NumberFormatException ex) {
                plugin.getLogger().warning("Ongeldig bord in signs.yml: " + raw);
            }
        }
    }

    private void save() {
        List<String> lines = new ArrayList<>();
        signs.forEach((location, arena) -> lines.add(location.serialize() + "," + arena));
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("signs", lines);
        String content = yaml.saveToString();
        tasks.async().execute(() -> {
            try {
                Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Kon signs.yml niet opslaan", ex);
            }
        });
    }

    public void register(Block block, String arena) {
        signs.put(SignLocation.of(block), arena);
        lastText.remove(arena);
        save();
    }

    public boolean unregister(Block block) {
        if (signs.remove(SignLocation.of(block)) != null) {
            save();
            return true;
        }
        return false;
    }

    public Optional<String> arenaAt(Block block) {
        return Optional.ofNullable(signs.get(SignLocation.of(block)));
    }

    /** Werkt alle borden van een arena bij, alleen als de tekst veranderd is. */
    public void update(String arena, Component state, int count, int max) {
        List<Component> lines = herald.renderList("sign.lines",
                Placeholder.unparsed("arena", arena),
                Placeholder.component("state", state),
                Placeholder.unparsed("count", String.valueOf(count)),
                Placeholder.unparsed("max", String.valueOf(max)));
        if (Objects.equals(lastText.get(arena), lines)) {
            return;
        }
        lastText.put(arena, lines);
        for (Map.Entry<SignLocation, String> entry : signs.entrySet()) {
            if (entry.getValue().equals(arena)) {
                write(entry.getKey(), lines);
            }
        }
    }

    /** Forceert een nieuwe update, bijvoorbeeld na herladen van de berichten. */
    public void invalidate() {
        lastText.clear();
    }

    private void write(SignLocation location, List<Component> lines) {
        World world = Bukkit.getWorld(location.world());
        if (world == null || !world.isChunkLoaded(location.x() >> 4, location.z() >> 4)) {
            return;
        }
        BlockState state = world.getBlockAt(location.x(), location.y(), location.z()).getState();
        if (!(state instanceof Sign sign)) {
            return;
        }
        SignSide side = sign.getSide(Side.FRONT);
        for (int i = 0; i < 4; i++) {
            side.line(i, i < lines.size() ? lines.get(i) : Component.empty());
        }
        sign.setWaxed(true);
        sign.update(false, false);
    }
}
