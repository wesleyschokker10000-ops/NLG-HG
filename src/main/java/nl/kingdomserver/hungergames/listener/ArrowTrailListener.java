package nl.kingdomserver.hungergames.listener;

import nl.kingdomserver.hungergames.cosmetic.CosmeticCategory;
import nl.kingdomserver.hungergames.cosmetic.CosmeticRegistry;
import nl.kingdomserver.hungergames.cosmetic.CosmeticService;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Arrow Trails: tekent partikels achter vliegende pijlen van spelers met een actief pijlspoor (/arrowtrails).
 */
public final class ArrowTrailListener implements Listener, Runnable {

    private static final int MAX_TICKS = 200;

    private static final class TrackedArrow {
        final AbstractArrow arrow;
        final CosmeticRegistry.Item trail;
        int ticks;

        TrackedArrow(AbstractArrow arrow, CosmeticRegistry.Item trail) {
            this.arrow = arrow;
            this.trail = trail;
        }
    }

    private final CosmeticService cosmetics;
    private final Map<Integer, TrackedArrow> active = new LinkedHashMap<>();

    public ArrowTrailListener(CosmeticService cosmetics) {
        this.cosmetics = cosmetics;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow) || !(arrow.getShooter() instanceof Player shooter)) {
            return;
        }
        cosmetics.equipped(shooter.getUniqueId(), CosmeticCategory.ARROW_TRAIL)
                .ifPresent(trail -> active.put(arrow.getEntityId(), new TrackedArrow(arrow, trail)));
    }

    @Override
    public void run() {
        if (active.isEmpty()) {
            return;
        }
        Iterator<TrackedArrow> it = active.values().iterator();
        while (it.hasNext()) {
            TrackedArrow tracked = it.next();
            tracked.ticks++;
            AbstractArrow arrow = tracked.arrow;
            if (!arrow.isValid() || arrow.isDead() || arrow.isInBlock() || arrow.isOnGround() || tracked.ticks > MAX_TICKS) {
                it.remove();
                continue;
            }
            spawnTrail(arrow.getLocation(), tracked.trail, tracked.ticks);
        }
    }

    private static void spawnTrail(Location loc, CosmeticRegistry.Item trail, int ticks) {
        if (loc.getWorld() == null || trail.particle() == null) {
            return;
        }
        if (trail.rainbow()) {
            float hue = (ticks * 0.08f) % 1.0f;
            int rgb = java.awt.Color.HSBtoRGB(hue, 0.95f, 1.0f) & 0xFFFFFF;
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(rgb), 1.15f);
            loc.getWorld().spawnParticle(Particle.DUST, loc, 2, 0.04, 0.04, 0.04, 0, dust);
            return;
        }
        if (trail.particle() == Particle.DUST) {
            Color color = trail.dustColor() != null ? trail.dustColor() : Color.RED;
            Particle.DustOptions dust = new Particle.DustOptions(color, 1.15f);
            loc.getWorld().spawnParticle(Particle.DUST, loc, 2, 0.04, 0.04, 0.04, 0, dust);
            return;
        }
        loc.getWorld().spawnParticle(trail.particle(), loc, 2, 0.04, 0.04, 0.04, 0.01);
    }

    public void clear() {
        active.clear();
    }
}
