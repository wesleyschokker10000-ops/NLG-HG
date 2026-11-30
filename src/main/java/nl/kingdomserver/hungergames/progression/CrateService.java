package nl.kingdomserver.hungergames.progression;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.cosmetic.CosmeticCategory;
import nl.kingdomserver.hungergames.cosmetic.CosmeticRegistry;
import nl.kingdomserver.hungergames.cosmetic.CosmeticService;
import nl.kingdomserver.hungergames.loot.WeightedPicker;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.storage.Database;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Lobby Mystery Crate: beheert sleutels, fysieke kist-locatie(s) in de lobby en willekeurige beloningen.
 */
public final class CrateService {

    private final Plugin plugin;
    private final Database database;
    private final Tasks tasks;
    private final ConfigService config;
    private final CoinService coins;
    private final PointsService points;
    private final BoosterService boosters;
    private final CosmeticService cosmetics;
    private final Herald herald;
    private final SoundPalette sounds;
    private final Logger logger;
    private final File crateFile;
    private final ConcurrentHashMap<UUID, Integer> keyCache = new ConcurrentHashMap<>();
    private volatile String crateWorld = "";
    private volatile int crateX, crateY, crateZ;
    private volatile boolean hasCrateLocation;

    public CrateService(Plugin plugin, Database database, Tasks tasks, ConfigService config, CoinService coins,
                        PointsService points, BoosterService boosters, CosmeticService cosmetics,
                        Herald herald, SoundPalette sounds, Logger logger) {
        this.plugin = plugin;
        this.database = database;
        this.tasks = tasks;
        this.config = config;
        this.coins = coins;
        this.points = points;
        this.boosters = boosters;
        this.cosmetics = cosmetics;
        this.herald = herald;
        this.sounds = sounds;
        this.logger = logger;
        this.crateFile = new File(plugin.getDataFolder(), "crate.yml");
    }

    public boolean enabled() {
        PluginConfig.CrateConfig cfg = config.config().progression().crate();
        return cfg.enabled() && !cfg.rewards().isEmpty();
    }

    public void loadLocation() {
        if (!crateFile.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(crateFile.toPath(), StandardCharsets.UTF_8));
            if (yaml.contains("world")) {
                crateWorld = yaml.getString("world", "");
                crateX = yaml.getInt("x");
                crateY = yaml.getInt("y");
                crateZ = yaml.getInt("z");
                hasCrateLocation = !crateWorld.isEmpty();
            }
        } catch (IOException | InvalidConfigurationException ex) {
            logger.log(Level.WARNING, "Kon crate.yml niet lezen", ex);
        }
    }

    public void setCrateBlock(Block block) {
        crateWorld = block.getWorld().getName();
        crateX = block.getX();
        crateY = block.getY();
        crateZ = block.getZ();
        hasCrateLocation = true;
        saveLocation();
    }

    public void clearCrateBlock() {
        hasCrateLocation = false;
        crateWorld = "";
        saveLocation();
    }

    public boolean isCrateBlock(Block block) {
        if (!hasCrateLocation || block == null) {
            return false;
        }
        return block.getWorld().getName().equals(crateWorld)
                && block.getX() == crateX && block.getY() == crateY && block.getZ() == crateZ;
    }

    public Location crateLocation() {
        if (!hasCrateLocation) {
            return null;
        }
        World w = Bukkit.getWorld(crateWorld);
        return w == null ? null : new Location(w, crateX + 0.5, crateY + 1.0, crateZ + 0.5);
    }

    private void saveLocation() {
        YamlConfiguration yaml = new YamlConfiguration();
        if (hasCrateLocation) {
            yaml.set("world", crateWorld);
            yaml.set("x", crateX);
            yaml.set("y", crateY);
            yaml.set("z", crateZ);
        }
        String text = yaml.saveToString();
        CompletableFuture.runAsync(() -> {
            try {
                Files.writeString(crateFile.toPath(), text, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                logger.log(Level.WARNING, "Kon crate.yml niet opslaan", ex);
            }
        }, tasks.async());
    }

    public void load(UUID uuid) {
        String table = database.table(Database.CRATE_KEYS);
        database.supply(connection -> {
            try (PreparedStatement st = connection.prepareStatement("SELECT keys_count FROM " + table + " WHERE uuid = ?")) {
                st.setString(1, uuid.toString());
                try (ResultSet rs = st.executeQuery()) {
                    return rs.next() ? Math.max(0, rs.getInt(1)) : 0;
                }
            }
        }).thenAccept(count -> keyCache.put(uuid, count)).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon sleutels van " + uuid + " niet laden", error);
            return null;
        });
    }

    public void unload(UUID uuid) {
        keyCache.remove(uuid);
    }

    public int keys(UUID uuid) {
        return keyCache.getOrDefault(uuid, 0);
    }

    public void giveKeys(Player player, int amount) {
        if (amount == 0) {
            return;
        }
        UUID uuid = player.getUniqueId();
        keyCache.merge(uuid, Math.max(0, amount), (old, add) -> Math.max(0, old + amount));
        String table = database.table(Database.CRATE_KEYS);
        database.run(connection -> {
            try (PreparedStatement st = connection.prepareStatement(database.dialect().addCrateKeys(table))) {
                st.setString(1, uuid.toString());
                st.setInt(2, amount);
                st.executeUpdate();
            }
            if (amount < 0) {
                try (PreparedStatement clamp = connection.prepareStatement("UPDATE " + table + " SET keys_count = 0 WHERE uuid = ? AND keys_count < 0")) {
                    clamp.setString(1, uuid.toString());
                    clamp.executeUpdate();
                }
            }
        }).exceptionally(error -> {
            logger.log(Level.SEVERE, "Kon sleutels niet opslaan", error);
            return null;
        });
        if (amount > 0) {
            herald.send(player, "crate.keys-received", Placeholder.unparsed("amount", String.valueOf(amount)));
        }
    }

    public boolean consumeKey(Player player) {
        if (keys(player.getUniqueId()) <= 0) {
            return false;
        }
        giveKeys(player, -1);
        return true;
    }

    public PluginConfig.CrateReward rollReward() {
        WeightedPicker<PluginConfig.CrateReward> picker = new WeightedPicker<>();
        for (PluginConfig.CrateReward reward : config.config().progression().crate().rewards()) {
            picker.add(reward, reward.weight());
        }
        return picker.isEmpty() ? null : picker.pick(ThreadLocalRandom.current());
    }

    public void grantReward(Player player, PluginConfig.CrateReward reward) {
        if (reward == null || !player.isOnline()) {
            return;
        }
        switch (reward.type()) {
            case COINS -> {
                coins.add(player, reward.amount());
                herald.send(player, "crate.won", Placeholder.component("reward", herald.parse(reward.name())));
            }
            case POINTS -> {
                points.add(player, reward.amount());
                herald.send(player, "crate.won", Placeholder.component("reward", herald.parse(reward.name())));
            }
            case BOOSTER -> {
                boosters.activate(player, reward.amount(), 2.0);
                herald.send(player, "crate.won", Placeholder.component("reward", herald.parse(reward.name())));
            }
            case COSMETIC -> grantRandomCosmetic(player);
        }
        sounds.play(player, SoundPalette.Cue.CROWN);
    }

    private void grantRandomCosmetic(Player player) {
        CosmeticRegistry reg = cosmetics.registry();
        List<CosmeticRegistry.Item> unowned = new ArrayList<>();
        for (CosmeticCategory cat : CosmeticCategory.values()) {
            for (CosmeticRegistry.Item item : reg.all(cat)) {
                if (!item.free() && !cosmetics.owns(player.getUniqueId(), item)) {
                    unowned.add(item);
                }
            }
        }
        if (unowned.isEmpty()) {
            int refund = config.config().progression().crate().duplicateRefundCoins();
            coins.add(player, refund);
            herald.send(player, "crate.duplicate-refund", Placeholder.unparsed("coins", String.valueOf(refund)));
            return;
        }
        CosmeticRegistry.Item won = unowned.get(ThreadLocalRandom.current().nextInt(unowned.size()));
        cosmetics.grantFree(player, won);
        herald.send(player, "crate.won-cosmetic", Placeholder.component("item", won.name()));
    }

    public List<PluginConfig.CrateReward> rewards() {
        return config.config().progression().crate().rewards();
    }

    public Tasks tasks() {
        return tasks;
    }

    public Plugin plugin() {
        return plugin;
    }
}
