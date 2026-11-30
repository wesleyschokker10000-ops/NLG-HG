package nl.kingdomserver.hungergames.arena;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.command.Permissions;
import nl.kingdomserver.hungergames.theme.EffectPalette;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Toont pedestals, duelplekken, het midden en kisten met partikels aan beheerders
 * die in een template-wereld staan.
 */
public final class SetupVisualizer implements Runnable {

    private static final double VIEW_DISTANCE_SQUARED = 48 * 48;
    private static final double LABEL_DISTANCE_SQUARED = 2.5 * 2.5;

    private final Supplier<Collection<Arena>> arenas;
    private final EffectPalette effects;
    private final Herald herald;

    public SetupVisualizer(Supplier<Collection<Arena>> arenas, EffectPalette effects, Herald herald) {
        this.arenas = arenas;
        this.effects = effects;
        this.herald = herald;
    }

    @Override
    public void run() {
        Color primary = Color.fromRGB(herald.primary().value());
        Color accent = Color.fromRGB(herald.accent().value());
        Color parchment = Color.fromRGB(herald.parchment().value());
        for (Arena arena : arenas.get()) {
            World world = Bukkit.getWorld(arena.templateWorld());
            if (world == null) {
                continue;
            }
            List<Player> viewers = world.getPlayers().stream()
                    .filter(player -> Permissions.has(player, Permissions.ADMIN))
                    .toList();
            for (Player viewer : viewers) {
                show(viewer, world, arena, primary, accent, parchment);
            }
        }
    }

    private void show(Player viewer, World world, Arena arena, Color primary, Color accent, Color parchment) {
        Location eye = viewer.getLocation();
        String label = null;
        List<ArenaPoint> spawns = arena.spawns();
        for (int i = 0; i < spawns.size(); i++) {
            Location location = spawns.get(i).toLocation(world);
            double distance = location.distanceSquared(eye);
            if (distance <= VIEW_DISTANCE_SQUARED) {
                effects.marker(viewer, location, primary, 2.0);
                if (distance <= LABEL_DISTANCE_SQUARED) {
                    label = "admin.spawn-marker:" + (i + 1);
                }
            }
        }
        List<ArenaPoint> duel = arena.deathmatchSpawns();
        for (int i = 0; i < duel.size(); i++) {
            Location location = duel.get(i).toLocation(world);
            double distance = location.distanceSquared(eye);
            if (distance <= VIEW_DISTANCE_SQUARED) {
                effects.marker(viewer, location, accent, 2.0);
                if (distance <= LABEL_DISTANCE_SQUARED) {
                    label = "admin.deathmatch-marker:" + (i + 1);
                }
            }
        }
        if (arena.center() != null) {
            Location location = arena.center().toLocation(world);
            double distance = location.distanceSquared(eye);
            if (distance <= VIEW_DISTANCE_SQUARED) {
                effects.marker(viewer, location, primary, 4.0);
                if (distance <= LABEL_DISTANCE_SQUARED) {
                    label = "admin.center-marker:0";
                }
            }
        }
        for (Map.Entry<BlockPos, String> chest : arena.chests().entrySet()) {
            Location location = chest.getKey().center(world).add(0, 0.6, 0);
            if (location.distanceSquared(eye) <= VIEW_DISTANCE_SQUARED) {
                Color color = switch (chest.getValue()) {
                    case "schatkamer" -> primary;
                    case "tier2" -> accent;
                    default -> parchment;
                };
                effects.marker(viewer, location, color, 0.4);
            }
        }
        if (label != null) {
            int split = label.lastIndexOf(':');
            herald.actionBar(viewer, label.substring(0, split), Placeholder.unparsed("nr", label.substring(split + 1)));
        }
    }
}
