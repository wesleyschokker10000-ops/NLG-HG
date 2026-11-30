package nl.kingdomserver.hungergames.arena;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * De opzet van een toernooiveld: template-wereld, Wachtzaal, pedestals, kisten.
 * Posities (behalve de Wachtzaal) zijn relatief aan de template, zodat ze op elke kopie passen.
 * Wordt alleen op de main thread gewijzigd.
 */
public final class Arena {

    public static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");

    private final String name;
    private String templateWorld;
    private boolean enabled;
    private int minPlayers = 2;
    private int maxPlayers = 12;
    private int borderSize = 300;
    private String waitingWorld;
    private ArenaPoint waitingPoint;
    private ArenaPoint center;
    private final List<ArenaPoint> spawns = new ArrayList<>();
    private final List<ArenaPoint> deathmatchSpawns = new ArrayList<>();
    private final Map<BlockPos, String> chests = new LinkedHashMap<>();

    public Arena(String name, String templateWorld) {
        this.name = name;
        this.templateWorld = templateWorld;
    }

    public String name() {
        return name;
    }

    public String templateWorld() {
        return templateWorld;
    }

    public void templateWorld(String templateWorld) {
        this.templateWorld = templateWorld;
    }

    public boolean enabled() {
        return enabled;
    }

    public void enabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int minPlayers() {
        return minPlayers;
    }

    public int maxPlayers() {
        return maxPlayers;
    }

    public void players(int min, int max) {
        this.minPlayers = min;
        this.maxPlayers = max;
    }

    public int borderSize() {
        return borderSize;
    }

    public void borderSize(int borderSize) {
        this.borderSize = borderSize;
    }

    public boolean hasWaitingRoom() {
        return waitingWorld != null && waitingPoint != null;
    }

    public String waitingWorld() {
        return waitingWorld;
    }

    public ArenaPoint waitingPoint() {
        return waitingPoint;
    }

    /** De Wachtzaal als echte locatie, of null als de wereld niet geladen is. */
    public Location waitingRoom() {
        if (!hasWaitingRoom()) {
            return null;
        }
        World world = Bukkit.getWorld(waitingWorld);
        return world == null ? null : waitingPoint.toLocation(world);
    }

    public void waitingRoom(Location location) {
        this.waitingWorld = location.getWorld().getName();
        this.waitingPoint = ArenaPoint.of(location);
    }

    void waitingRoom(String world, ArenaPoint point) {
        this.waitingWorld = world;
        this.waitingPoint = point;
    }

    public ArenaPoint center() {
        return center;
    }

    public void center(ArenaPoint center) {
        this.center = center;
    }

    public List<ArenaPoint> spawns() {
        return Collections.unmodifiableList(spawns);
    }

    public int addSpawn(ArenaPoint point) {
        spawns.add(point);
        return spawns.size();
    }

    public boolean removeSpawn(int number) {
        if (number < 1 || number > spawns.size()) {
            return false;
        }
        spawns.remove(number - 1);
        return true;
    }

    public List<ArenaPoint> deathmatchSpawns() {
        return Collections.unmodifiableList(deathmatchSpawns);
    }

    public int addDeathmatchSpawn(ArenaPoint point) {
        deathmatchSpawns.add(point);
        return deathmatchSpawns.size();
    }

    public void clearDeathmatchSpawns() {
        deathmatchSpawns.clear();
    }

    public Map<BlockPos, String> chests() {
        return Collections.unmodifiableMap(chests);
    }

    public void chest(BlockPos pos, String tier) {
        chests.put(pos, tier);
    }

    public boolean hasChest(BlockPos pos) {
        return chests.containsKey(pos);
    }

    public void removeChest(BlockPos pos) {
        chests.remove(pos);
    }
}
