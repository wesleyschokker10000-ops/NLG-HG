package nl.kingdomserver.hungergames.arena;

import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Zoekt alle kisten (geen tonnen) binnen een straal. Chunks worden async geladen;
 * het uitlezen gebeurt op de main thread.
 */
public final class ChestScanner {

    public record Result(int found, int added) {
    }

    private final Tasks tasks;

    public ChestScanner(Tasks tasks) {
        this.tasks = tasks;
    }

    public CompletableFuture<Result> scan(Arena arena, World world, double centerX, double centerZ, int radius, int schatkamerRadius) {
        int minChunkX = (int) Math.floor((centerX - radius) / 16.0);
        int maxChunkX = (int) Math.floor((centerX + radius) / 16.0);
        int minChunkZ = (int) Math.floor((centerZ - radius) / 16.0);
        int maxChunkZ = (int) Math.floor((centerZ + radius) / 16.0);
        List<CompletableFuture<Chunk>> loads = new ArrayList<>();
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                loads.add(world.getChunkAtAsync(cx, cz, false));
            }
        }
        double radiusSquared = (double) radius * radius;
        double schatkamerSquared = (double) schatkamerRadius * schatkamerRadius;
        return CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new)).thenApplyAsync(ignored -> {
            int found = 0;
            int added = 0;
            for (CompletableFuture<Chunk> load : loads) {
                Chunk chunk = load.join();
                if (chunk == null) {
                    continue;
                }
                for (BlockState state : chunk.getTileEntities()) {
                    BlockPos pos = BlockPos.of(state.getBlock());
                    if (state instanceof Barrel) {
                        // tonnen tellen niet als kist; oude registraties worden opgeruimd
                        arena.removeChest(pos);
                        continue;
                    }
                    if (!(state instanceof Chest)) {
                        continue;
                    }
                    double distance = pos.horizontalDistanceSquared(centerX, centerZ);
                    if (distance > radiusSquared) {
                        continue;
                    }
                    found++;
                    if (!arena.hasChest(pos)) {
                        arena.chest(pos, distance <= schatkamerSquared ? "schatkamer" : "tier1");
                        added++;
                    }
                }
            }
            return new Result(found, added);
        }, tasks.main());
    }
}
