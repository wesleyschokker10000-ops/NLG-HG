package nl.kingdomserver.hungergames.game;

import nl.kingdomserver.hungergames.arena.ArenaPoint;
import nl.kingdomserver.hungergames.config.PluginConfig;
import org.bukkit.World;
import org.bukkit.WorldBorder;

/**
 * De muren van het toernooiveld: de wereldrand van de (eigen) speelwereld.
 */
final class BorderController {

    private WorldBorder border;

    void setup(World world, ArenaPoint center, int size, PluginConfig.Border settings) {
        border = world.getWorldBorder();
        border.setCenter(center.x(), center.z());
        border.setSize(size);
        border.setDamageAmount(settings.damagePerBlock());
        border.setDamageBuffer(settings.damageBuffer());
        border.setWarningDistance(settings.warningDistance());
        border.setWarningTime(15);
    }

    void shrinkTo(double size, int seconds) {
        if (border == null) {
            return;
        }
        if (seconds <= 0) {
            border.setSize(size);
        } else {
            border.setSize(size, java.util.concurrent.TimeUnit.SECONDS, seconds);
        }
    }

    void center(ArenaPoint center) {
        if (border != null) {
            border.setCenter(center.x(), center.z());
        }
    }

    /** Huidige grootte in blokken, of -1 als er nog geen rand is. */
    int size() {
        return border == null ? -1 : (int) Math.round(border.getSize());
    }

    void reset() {
        border = null;
    }
}
