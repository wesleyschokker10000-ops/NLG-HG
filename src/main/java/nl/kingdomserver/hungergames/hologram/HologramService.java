package nl.kingdomserver.hungergames.hologram;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.kingdom.Kingdom;
import nl.kingdomserver.hungergames.kingdom.KingdomRegistry;
import nl.kingdomserver.hungergames.progression.KingdomMasteryService;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.KingdomStatsService;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.stats.StatsService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Zwevende ranglijsten (text displays) in de Wachtzaal. De plekken staan in holograms.yml;
 * de entiteiten worden niet opgeslagen in de wereld en worden bij het opstarten opnieuw gezet.
 * Draait elke seconde op de main thread; de cijfers worden elke paar minuten opnieuw opgehaald.
 */
public final class HologramService implements Runnable {

    public enum Type {
        WINS("wins"), KILLS("kills"), DEATHS("deaths"), CHESTS("kisten"), POINTS("punten"), COINS("coins"),
        KINGDOMS("kingdoms"), WEEKLY_KINGDOMS("weekkingdoms");

        private final String id;

        Type(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public static Optional<Type> byId(String id) {
            return Arrays.stream(values()).filter(type -> type.id.equalsIgnoreCase(id)).findFirst();
        }
    }

    public record Hologram(int id, Type type, String world, double x, double y, double z) {

        Location location() {
            World target = Bukkit.getWorld(world);
            return target == null ? null : new Location(target, x, y, z);
        }
    }

    private final Plugin plugin;
    private final Tasks tasks;
    private final ConfigService config;
    private final Herald herald;
    private final StatsService stats;
    private final PointsService points;
    private final CoinService coins;
    private final KingdomStatsService kingdomStats;
    private final KingdomMasteryService mastery;
    private final Supplier<KingdomRegistry> kingdoms;
    private final File file;
    private final NamespacedKey key;
    private final List<Hologram> holograms = new ArrayList<>();
    private final Map<Integer, UUID> entities = new HashMap<>();
    private final Map<Integer, Component> texts = new HashMap<>();
    private int seconds;

    public HologramService(Plugin plugin, Tasks tasks, ConfigService config, Herald herald, StatsService stats,
                           PointsService points, CoinService coins, KingdomStatsService kingdomStats,
                           KingdomMasteryService mastery, Supplier<KingdomRegistry> kingdoms) {
        this.plugin = plugin;
        this.tasks = tasks;
        this.config = config;
        this.herald = herald;
        this.stats = stats;
        this.points = points;
        this.coins = coins;
        this.kingdomStats = kingdomStats;
        this.mastery = mastery;
        this.kingdoms = kingdoms;
        this.file = new File(plugin.getDataFolder(), "holograms.yml");
        this.key = new NamespacedKey(plugin, "hologram");
    }

    public void load() {
        holograms.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file.toPath(), StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException ex) {
            plugin.getLogger().log(Level.WARNING, "Kon holograms.yml niet lezen; er worden geen ranglijsten getoond.", ex);
            return;
        }
        for (Map<?, ?> map : yaml.getMapList("holograms")) {
            Optional<Type> type = Type.byId(String.valueOf(map.get("type")));
            Object world = map.get("world");
            if (type.isEmpty() || world == null || !(map.get("id") instanceof Number id)
                    || !(map.get("x") instanceof Number x) || !(map.get("y") instanceof Number y) || !(map.get("z") instanceof Number z)) {
                plugin.getLogger().warning("Ongeldige ranglijst in holograms.yml overgeslagen: " + map);
                continue;
            }
            holograms.add(new Hologram(id.intValue(), type.get(), String.valueOf(world), x.doubleValue(), y.doubleValue(), z.doubleValue()));
        }
    }

    public List<Hologram> all() {
        return List.copyOf(holograms);
    }

    public Hologram add(Type type, Location location) {
        int id = holograms.stream().mapToInt(Hologram::id).max().orElse(0) + 1;
        Hologram hologram = new Hologram(id, type, location.getWorld().getName(), location.getX(), location.getY(), location.getZ());
        holograms.add(hologram);
        save();
        seconds = 0;
        refresh(hologram);
        return hologram;
    }

    /** Verwijdert de dichtstbijzijnde ranglijst binnen {@code radius} blokken. */
    public Optional<Hologram> removeNear(Location location, double radius) {
        Hologram nearest = null;
        double best = radius * radius;
        for (Hologram hologram : holograms) {
            Location at = hologram.location();
            if (at != null && at.getWorld().equals(location.getWorld()) && at.distanceSquared(location) <= best) {
                best = at.distanceSquared(location);
                nearest = hologram;
            }
        }
        if (nearest == null) {
            return Optional.empty();
        }
        holograms.remove(nearest);
        despawn(nearest.id());
        texts.remove(nearest.id());
        save();
        return Optional.of(nearest);
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Hologram hologram : holograms) {
            Map<String, Object> map = new java.util.LinkedHashMap<>();
            map.put("id", hologram.id());
            map.put("type", hologram.type().id());
            map.put("world", hologram.world());
            map.put("x", hologram.x());
            map.put("y", hologram.y());
            map.put("z", hologram.z());
            list.add(map);
        }
        yaml.set("holograms", list);
        String content = yaml.saveToString();
        CompletableFuture.runAsync(() -> {
            try {
                Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Kon holograms.yml niet opslaan", ex);
            }
        }, tasks.async());
    }

    @Override
    public void run() {
        if (holograms.isEmpty()) {
            return;
        }
        boolean fetch = seconds <= 0;
        seconds = fetch ? config.config().holograms().refreshSeconds() : seconds - 1;
        for (Hologram hologram : holograms) {
            if (fetch) {
                refresh(hologram);
            } else {
                show(hologram);
            }
        }
    }

    /** Haalt nieuwe cijfers op (async) en zet ze daarna op de main thread neer. */
    private void refresh(Hologram hologram) {
        int size = config.config().holograms().size();
        lines(hologram.type(), size).whenCompleteAsync((lines, error) -> {
            if (error != null) {
                plugin.getLogger().log(Level.WARNING, "Kon ranglijst " + hologram.type().id() + " niet ophalen", error);
                return;
            }
            if (!holograms.contains(hologram)) {
                return;
            }
            List<Component> all = new ArrayList<>();
            all.add(herald.render("hologram.title-" + hologram.type().id()));
            all.addAll(lines.isEmpty() ? List.of(herald.render("hologram.empty")) : lines);
            all.add(herald.render("hologram.footer"));
            texts.put(hologram.id(), Component.join(JoinConfiguration.newlines(), all));
            show(hologram);
        }, tasks.main());
    }

    private CompletableFuture<List<Component>> lines(Type type, int size) {
        return switch (type) {
            case WINS, KILLS, DEATHS, CHESTS -> {
                StatsService.TopType topType = switch (type) {
                    case WINS -> StatsService.TopType.WINS;
                    case KILLS -> StatsService.TopType.KILLS;
                    case DEATHS -> StatsService.TopType.DEATHS;
                    default -> StatsService.TopType.CHESTS;
                };
                yield stats.top(topType, size).thenApply(entries -> {
                    List<Component> lines = new ArrayList<>();
                    for (int i = 0; i < entries.size(); i++) {
                        lines.add(entry(i + 1, entries.get(i).name(), entries.get(i).value()));
                    }
                    return lines;
                });
            }
            case POINTS -> points.top(size).thenApply(entries -> {
                List<Component> lines = new ArrayList<>();
                for (int i = 0; i < entries.size(); i++) {
                    lines.add(entry(i + 1, entries.get(i).name(), entries.get(i).value()));
                }
                return lines;
            });
            case COINS -> coins.top(size).thenApply(entries -> {
                List<Component> lines = new ArrayList<>();
                for (int i = 0; i < entries.size(); i++) {
                    lines.add(entry(i + 1, entries.get(i).name(), entries.get(i).value()));
                }
                return lines;
            });
            case KINGDOMS, WEEKLY_KINGDOMS -> CompletableFuture.supplyAsync(() -> {
                List<Component> lines = new ArrayList<>();
                List<KingdomStatsService.KingdomStats> ranking = type == Type.WEEKLY_KINGDOMS
                        ? mastery.weeklyRanking() : kingdomStats.ranking();
                KingdomRegistry registry = kingdoms.get();
                for (int i = 0; i < Math.min(size, ranking.size()); i++) {
                    KingdomStatsService.KingdomStats row = ranking.get(i);
                    Component name = registry.get(row.kingdom()).map(Kingdom::name).orElse(Component.text(row.kingdom()));
                    lines.add(herald.render("hologram.kingdom-entry",
                            Placeholder.unparsed("nr", String.valueOf(i + 1)),
                            Placeholder.component("kingdom", name),
                            Placeholder.unparsed("wins", String.valueOf(row.wins())),
                            Placeholder.unparsed("kills", String.valueOf(row.kills()))));
                }
                return lines;
            }, tasks.main());
        };
    }

    private Component entry(int nr, String name, int value) {
        return herald.render(nr <= 3 ? "hologram.entry-top" : "hologram.entry",
                Placeholder.unparsed("nr", String.valueOf(nr)),
                Placeholder.unparsed("player", name),
                Placeholder.unparsed("value", String.valueOf(value)));
    }

    /** Zorgt dat de text display er staat (bijvoorbeeld na het laden van de chunk) en de juiste tekst heeft. */
    private void show(Hologram hologram) {
        Component text = texts.get(hologram.id());
        Location location = hologram.location();
        if (text == null || location == null || !location.isChunkLoaded()) {
            return;
        }
        UUID uuid = entities.get(hologram.id());
        Entity existing = uuid == null ? null : Bukkit.getEntity(uuid);
        if (existing instanceof TextDisplay display && display.isValid()) {
            if (!text.equals(display.text())) {
                display.text(text);
            }
            return;
        }
        TextDisplay display = location.getWorld().spawn(location, TextDisplay.class, spawned -> {
            spawned.setPersistent(false);
            spawned.setBillboard(Display.Billboard.CENTER);
            spawned.setAlignment(TextDisplay.TextAlignment.CENTER);
            spawned.setLineWidth(300);
            spawned.setShadowed(true);
            spawned.setBackgroundColor(Color.fromARGB(110, 20, 12, 4));
            spawned.text(text);
            spawned.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, hologram.id());
        });
        entities.put(hologram.id(), display.getUniqueId());
    }

    private void despawn(int id) {
        UUID uuid = entities.remove(id);
        Entity entity = uuid == null ? null : Bukkit.getEntity(uuid);
        if (entity != null) {
            entity.remove();
        }
    }

    public void shutdown() {
        for (Integer id : List.copyOf(entities.keySet())) {
            despawn(id);
        }
        texts.clear();
    }

    public static List<String> typeIds() {
        return Arrays.stream(Type.values()).map(type -> type.id().toLowerCase(Locale.ROOT)).toList();
    }
}
