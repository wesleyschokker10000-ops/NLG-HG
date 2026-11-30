package nl.kingdomserver.hungergames.arena;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Een positie binnen een arena, zonder wereld. Wordt bij elke game op de
 * gekopieerde wereld toegepast.
 */
public record ArenaPoint(double x, double y, double z, float yaw, float pitch) {

    public static ArenaPoint of(Location location) {
        return new ArenaPoint(location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
    }

    /** Midden van het blok waarop de speler staat, met afgeronde kijkrichting. */
    public static ArenaPoint centered(Location location) {
        return new ArenaPoint(location.getBlockX() + 0.5, location.getY(), location.getBlockZ() + 0.5,
                Math.round(location.getYaw() / 15f) * 15f, 0f);
    }

    public Location toLocation(World world) {
        return new Location(world, x, y, z, yaw, pitch);
    }

    /** Dezelfde positie, maar kijkend naar het opgegeven punt. */
    public ArenaPoint facing(ArenaPoint target) {
        double dx = target.x - x;
        double dz = target.z - z;
        float newYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        return new ArenaPoint(x, y, z, newYaw, 0f);
    }

    public double horizontalDistanceSquared(double ox, double oz) {
        double dx = x - ox;
        double dz = z - oz;
        return dx * dx + dz * dz;
    }

    public Map<String, Object> serialize() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("x", round(x));
        map.put("y", round(y));
        map.put("z", round(z));
        map.put("yaw", (double) Math.round(yaw * 10f) / 10.0);
        map.put("pitch", (double) Math.round(pitch * 10f) / 10.0);
        return map;
    }

    public static ArenaPoint deserialize(Map<?, ?> map) {
        return new ArenaPoint(num(map.get("x")), num(map.get("y")), num(map.get("z")),
                (float) num(map.get("yaw")), (float) num(map.get("pitch")));
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private static double num(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        throw new IllegalArgumentException("verwacht een getal, kreeg '" + value + "'");
    }
}
