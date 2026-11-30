package nl.kingdomserver.hungergames.util;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Centrale plek voor het wisselen tussen main thread en achtergrondthreads.
 */
public final class Tasks {

    private final Plugin plugin;
    private final ExecutorService async;
    private final Executor main;

    public Tasks(Plugin plugin) {
        this.plugin = plugin;
        AtomicInteger counter = new AtomicInteger();
        this.async = Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "KingdomToernooi-IO-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        this.main = runnable -> {
            if (Bukkit.isPrimaryThread()) {
                runnable.run();
            } else if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, runnable);
            }
        };
    }

    /** Voert uit op de main thread (direct als we er al op zitten). */
    public Executor main() {
        return main;
    }

    /** Achtergrondthreads voor bestands-I/O. */
    public Executor async() {
        return async;
    }

    public BukkitTask timer(Runnable runnable, long delayTicks, long periodTicks) {
        return Bukkit.getScheduler().runTaskTimer(plugin, runnable, delayTicks, periodTicks);
    }

    public BukkitTask later(Runnable runnable, long delayTicks) {
        return Bukkit.getScheduler().runTaskLater(plugin, runnable, delayTicks);
    }

    public void shutdown() {
        async.shutdown();
        try {
            if (!async.awaitTermination(10, TimeUnit.SECONDS)) {
                async.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            async.shutdownNow();
        }
    }
}
