package nl.kingdomserver.hungergames.arena;

import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Elk toernooi speelt op een verse kopie van een template-wereld.
 * Kopiëren en verwijderen gebeurt async; laden en unloaden op de main thread.
 */
public final class TemplateWorldService {

    public static final String GAME_PREFIX = "toernooi_";

    private static final Pattern WORLD_NAME = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Set<String> SKIPPED_FILES = Set.of("uid.dat", "session.lock");
    private static final Set<String> SKIPPED_DIRS = Set.of("playerdata", "stats", "advancements");

    private final Tasks tasks;
    private final Logger logger;
    private final AtomicInteger counter = new AtomicInteger();
    private volatile List<String> cachedTemplates = List.of();

    public TemplateWorldService(Plugin plugin, Tasks tasks) {
        this.tasks = tasks;
        this.logger = plugin.getLogger();
    }

    public static boolean isGameWorld(World world) {
        return world.getName().startsWith(GAME_PREFIX);
    }

    private File container() {
        return Bukkit.getWorldContainer();
    }

    public boolean isValidTemplateName(String name) {
        if (!WORLD_NAME.matcher(name).matches() || name.toLowerCase(Locale.ROOT).startsWith(GAME_PREFIX)) {
            return false;
        }
        String main = Bukkit.getWorlds().getFirst().getName();
        return !name.equals(main) && !name.equals(main + "_nether") && !name.equals(main + "_the_end");
    }

    public boolean templateExists(String name) {
        return new File(new File(container(), name), "level.dat").isFile();
    }

    /** Namen van mogelijke templates voor tab-completion (wordt async ververst). */
    public List<String> templateSuggestions() {
        CompletableFuture.runAsync(() -> {
            List<String> found = new ArrayList<>();
            File[] dirs = container().listFiles(File::isDirectory);
            if (dirs != null) {
                for (File dir : dirs) {
                    if (new File(dir, "level.dat").isFile() && !dir.getName().startsWith(GAME_PREFIX)) {
                        found.add(dir.getName());
                    }
                }
            }
            cachedTemplates = List.copyOf(found);
        }, tasks.async());
        return cachedTemplates;
    }

    /** Laadt de template zodat een beheerder hem kan inrichten. */
    public World loadForEditing(String name) {
        World loaded = Bukkit.getWorld(name);
        if (loaded != null) {
            return loaded;
        }
        World world = new WorldCreator(name).createWorld();
        if (world != null) {
            world.setAutoSave(true);
        }
        return world;
    }

    /**
     * Slaat een geladen template op en unloadt hem, zodat hij veilig gekopieerd kan worden.
     *
     * @return false als het unloaden mislukte
     */
    public boolean unloadTemplate(String name, Location evacuate) {
        World world = Bukkit.getWorld(name);
        if (world == null) {
            return true;
        }
        for (Player player : List.copyOf(world.getPlayers())) {
            player.teleport(evacuate != null ? evacuate : Bukkit.getWorlds().getFirst().getSpawnLocation());
        }
        world.save();
        return Bukkit.unloadWorld(world, true);
    }

    /**
     * Maakt een verse speelwereld voor deze arena. De future voltooit op de main thread.
     */
    public CompletableFuture<World> createGameWorld(Arena arena, boolean fireSpread) {
        String template = arena.templateWorld();
        if (!templateExists(template)) {
            return CompletableFuture.failedFuture(new IllegalStateException("Template-wereld " + template + " bestaat niet"));
        }
        World loadedTemplate = Bukkit.getWorld(template);
        if (loadedTemplate != null) {
            if (!loadedTemplate.getPlayers().isEmpty() || !unloadTemplate(template, null)) {
                return CompletableFuture.failedFuture(new IllegalStateException("Template-wereld " + template + " is in gebruik"));
            }
        }
        String copyName = GAME_PREFIX + arena.name() + "_" + counter.incrementAndGet() + "_"
                + Long.toString(System.currentTimeMillis() % 2_176_782_336L, 36);
        Path source = new File(container(), template).toPath();
        Path target = new File(container(), copyName).toPath();
        return CompletableFuture.runAsync(() -> {
                    try {
                        copy(source, target);
                    } catch (IOException ex) {
                        deleteQuietly(target);
                        throw new CompletionException(ex);
                    }
                }, tasks.async())
                .thenApplyAsync(ignored -> {
                    World world = new WorldCreator(copyName).createWorld();
                    if (world == null) {
                        throw new IllegalStateException("Kon wereld " + copyName + " niet laden");
                    }
                    configure(world, fireSpread);
                    return world;
                }, tasks.main());
    }

    private void configure(World world, boolean fireSpread) {
        world.setAutoSave(false);
        world.setDifficulty(Difficulty.NORMAL);
        world.setPVP(false);
        world.setStorm(false);
        world.setThundering(false);
        world.setSpawnFlags(false, false);
        world.setGameRule(GameRule.SPAWN_CHUNK_RADIUS, 0);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.DO_PATROL_SPAWNING, false);
        world.setGameRule(GameRule.DO_TRADER_SPAWNING, false);
        world.setGameRule(GameRule.DO_WARDEN_SPAWNING, false);
        world.setGameRule(GameRule.DO_INSOMNIA, false);
        world.setGameRule(GameRule.MOB_GRIEFING, false);
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        world.setGameRule(GameRule.SHOW_DEATH_MESSAGES, false);
        world.setGameRule(GameRule.KEEP_INVENTORY, false);
        world.setGameRule(GameRule.DO_IMMEDIATE_RESPAWN, true);
        world.setGameRule(GameRule.NATURAL_REGENERATION, true);
        world.setGameRule(GameRule.DO_FIRE_TICK, fireSpread);
        world.setGameRule(GameRule.SPECTATORS_GENERATE_CHUNKS, false);
    }

    /**
     * Unloadt een speelwereld zonder op te slaan en verwijdert hem async.
     */
    public CompletableFuture<Void> disposeGameWorld(World world, Location evacuate) {
        if (world == null) {
            return CompletableFuture.completedFuture(null);
        }
        Location safe = evacuate != null ? evacuate : Bukkit.getWorlds().getFirst().getSpawnLocation();
        for (Player player : List.copyOf(world.getPlayers())) {
            player.teleport(safe);
        }
        Path folder = world.getWorldFolder().toPath();
        String name = world.getName();
        if (!Bukkit.unloadWorld(world, false)) {
            logger.warning("Kon speelwereld " + name + " niet unloaden; hij wordt bij de volgende start opgeruimd.");
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.runAsync(() -> deleteWithRetry(folder), tasks.async());
    }

    /** Verwijdert achtergebleven speelwerelden (bijvoorbeeld na een crash). */
    public void cleanupOrphans() {
        Set<String> loaded = new HashSet<>();
        for (World world : Bukkit.getWorlds()) {
            loaded.add(world.getName());
        }
        File root = container();
        CompletableFuture.runAsync(() -> {
            File[] dirs = root.listFiles(file -> file.isDirectory() && file.getName().startsWith(GAME_PREFIX));
            if (dirs == null) {
                return;
            }
            for (File dir : dirs) {
                if (!loaded.contains(dir.getName())) {
                    logger.info("Achtergebleven speelwereld " + dir.getName() + " wordt opgeruimd.");
                    deleteWithRetry(dir.toPath());
                }
            }
        }, tasks.async());
    }

    /** Synchroon unloaden tijdens het afsluiten; verwijderen gebeurt bij de volgende start. */
    public void unloadForShutdown(World world) {
        if (world != null && !Bukkit.unloadWorld(world, false)) {
            logger.warning("Kon speelwereld " + world.getName() + " niet unloaden tijdens het afsluiten.");
        }
    }

    private static void copy(Path source, Path target) throws IOException {
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                if (dir.getParent() != null && dir.getParent().equals(source) && SKIPPED_DIRS.contains(dir.getFileName().toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                Files.createDirectories(target.resolve(source.relativize(dir)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (file.getParent().equals(source) && SKIPPED_FILES.contains(file.getFileName().toString())) {
                    return FileVisitResult.CONTINUE;
                }
                Files.copy(file, target.resolve(source.relativize(file)), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private void deleteWithRetry(Path folder) {
        for (int attempt = 1; attempt <= 5; attempt++) {
            try {
                deleteRecursively(folder);
                return;
            } catch (IOException ex) {
                if (attempt == 5) {
                    logger.log(Level.WARNING, "Kon speelwereld " + folder.getFileName() + " niet verwijderen; volgende start opnieuw.", ex);
                    return;
                }
                try {
                    Thread.sleep(500L * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private static void deleteQuietly(Path folder) {
        try {
            deleteRecursively(folder);
        } catch (IOException ignored) {
            // wordt bij de volgende start door cleanupOrphans opgeruimd
        }
    }

    private static void deleteRecursively(Path folder) throws IOException {
        if (!Files.exists(folder)) {
            return;
        }
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                if (exc != null) {
                    throw exc;
                }
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
