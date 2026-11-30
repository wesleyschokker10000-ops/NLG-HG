package nl.kingdomserver.hungergames.ui;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Eén bossbar per toernooi met de fase en de voortgang.
 */
public final class GameBossBar {

    private final BossBar bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
    private final Set<UUID> viewers = new HashSet<>();

    public void show(Player player) {
        if (viewers.add(player.getUniqueId())) {
            player.showBossBar(bar);
        }
    }

    public void hide(Player player) {
        if (viewers.remove(player.getUniqueId())) {
            player.hideBossBar(bar);
        }
    }

    public void update(Component name, float progress, BossBar.Color color) {
        float clamped = Math.max(0f, Math.min(1f, progress));
        if (!Objects.equals(bar.name(), name)) {
            bar.name(name);
        }
        if (bar.progress() != clamped) {
            bar.progress(clamped);
        }
        if (bar.color() != color) {
            bar.color(color);
        }
    }
}
