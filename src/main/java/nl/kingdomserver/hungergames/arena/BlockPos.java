package nl.kingdomserver.hungergames.arena;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * Blokpositie zonder wereld (voor kisten en bordjes).
 */
public record BlockPos(int x, int y, int z) {

    public static BlockPos of(Block block) {
        return new BlockPos(block.getX(), block.getY(), block.getZ());
    }

    public static BlockPos of(Location location) {
        return new BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public Block toBlock(World world) {
        return world.getBlockAt(x, y, z);
    }

    public Location center(World world) {
        return new Location(world, x + 0.5, y + 0.5, z + 0.5);
    }

    public double horizontalDistanceSquared(double ox, double oz) {
        double dx = x + 0.5 - ox;
        double dz = z + 0.5 - oz;
        return dx * dx + dz * dz;
    }

    public String serialize() {
        return x + "," + y + "," + z;
    }

    public static BlockPos parse(String raw) {
        String[] parts = raw.split(",");
        if (parts.length != 3) {
            throw new IllegalArgumentException("verwacht x,y,z, kreeg '" + raw + "'");
        }
        return new BlockPos(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim()));
    }
}
