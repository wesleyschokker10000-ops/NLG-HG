package nl.kingdomserver.hungergames.player;

import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Bewaart en herstelt de status van spelers die het Toernooi betreden.
 * <p>
 * Volgorde bij inschrijven: snapshot maken, async opslaan, en pas na een geslaagde
 * opslag de inventory leegmaken. Zo gaat er bij een crash nooit iets verloren.
 */
public final class PlayerStateService {

    private final SnapshotStore store;
    private final Tasks tasks;
    private final Logger logger;
    private final Map<UUID, PlayerSnapshot> active = new ConcurrentHashMap<>();

    public PlayerStateService(SnapshotStore store, Tasks tasks, Logger logger) {
        this.store = store;
        this.tasks = tasks;
        this.logger = logger;
    }

    /**
     * Legt de status vast en slaat die persistent op.
     * De future voltooit op de main thread met de opgeslagen snapshot, of null als opslaan mislukte.
     */
    public CompletableFuture<PlayerSnapshot> capture(Player player) {
        UUID uuid = player.getUniqueId();
        PlayerSnapshot snapshot = PlayerSnapshot.capture(player);
        byte[] data;
        try {
            data = snapshot.toBytes();
        } catch (RuntimeException ex) {
            logger.log(Level.SEVERE, "Kon spelerstatus van " + player.getName() + " niet vastleggen", ex);
            return CompletableFuture.completedFuture(null);
        }
        active.put(uuid, snapshot);
        return store.save(uuid, data).handleAsync((ignored, error) -> {
            if (error != null) {
                logger.log(Level.SEVERE, "Kon spelerstatus van " + player.getName() + " niet opslaan", error);
                active.remove(uuid, snapshot);
                return null;
            }
            return snapshot;
        }, tasks.main());
    }

    public boolean hasSnapshot(UUID uuid) {
        return active.containsKey(uuid);
    }

    /**
     * Vergeet deze snapshot zonder hem toe te passen (de speler is nooit aangepast).
     * Een nieuwere snapshot van dezelfde speler blijft onaangeroerd.
     */
    public void discard(UUID uuid, PlayerSnapshot snapshot) {
        if (active.remove(uuid, snapshot)) {
            deleteStored(uuid);
        }
    }

    /** Vergeet de actuele snapshot van deze speler (bij afsluiten tijdens het inschrijven). */
    public void discard(UUID uuid) {
        if (active.remove(uuid) != null) {
            deleteStored(uuid);
        }
    }

    private void deleteStored(UUID uuid) {
        store.delete(uuid).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon snapshot van " + uuid + " niet verwijderen", error);
            return null;
        });
    }

    /**
     * Zet de speler terug zoals hij binnenkwam en teleporteert hem.
     *
     * @param destination doel, of null voor de oorspronkelijke locatie
     * @param teleport    false als de speler al ergens anders heen gaat (bijvoorbeeld tijdens een teleport-event)
     */
    public void restore(Player player, Location destination, boolean teleport) {
        UUID uuid = player.getUniqueId();
        PlayerSnapshot snapshot = active.remove(uuid);
        Location target = destination;
        if (snapshot == null) {
            logger.warning("Geen snapshot gevonden voor " + player.getName() + "; speler wordt veilig gereset.");
            resetToSafeState(player);
        } else {
            snapshot.apply(player);
            if (target == null) {
                target = snapshot.location();
            }
        }
        if (teleport) {
            player.teleport(target != null ? target : Bukkit.getWorlds().getFirst().getSpawnLocation());
        }
        if (snapshot != null) {
            store.delete(uuid).exceptionally(error -> {
                logger.log(Level.WARNING, "Kon snapshot van " + player.getName() + " niet verwijderen", error);
                return null;
            });
        }
    }

    /**
     * Herstel na een crash: als er een opgeslagen snapshot is voor een speler die
     * niet in een toernooi zit, wordt die toegepast.
     */
    public void recover(Player player, Supplier<Location> lobby, Consumer<Player> onRecovered) {
        UUID uuid = player.getUniqueId();
        if (active.containsKey(uuid)) {
            return;
        }
        store.load(uuid).thenAcceptAsync((Optional<byte[]> data) -> {
            if (data.isEmpty() || !player.isOnline() || active.containsKey(uuid)) {
                return;
            }
            PlayerSnapshot snapshot;
            try {
                snapshot = PlayerSnapshot.fromBytes(data.get());
            } catch (IOException | RuntimeException ex) {
                logger.log(Level.SEVERE, "Snapshot van " + player.getName() + " is onleesbaar en blijft bewaard voor handmatig herstel", ex);
                return;
            }
            snapshot.apply(player);
            Location target = lobby.get();
            if (target == null) {
                target = snapshot.location();
            }
            if (target != null) {
                player.teleport(target);
            }
            store.delete(uuid).exceptionally(error -> {
                logger.log(Level.WARNING, "Kon herstelde snapshot van " + player.getName() + " niet verwijderen", error);
                return null;
            });
            logger.info("Spelerstatus van " + player.getName() + " hersteld na een onderbroken toernooi.");
            onRecovered.accept(player);
        }, tasks.main()).exceptionally(error -> {
            logger.log(Level.WARNING, "Kon snapshot van " + player.getName() + " niet laden", error);
            return null;
        });
    }

    /** Maakt een speler schoon voor de Wachtzaal of het toernooiveld. */
    public void prepare(Player player, GameMode mode) {
        FreezeEffect.clear(player);
        player.getInventory().clear();
        player.setItemOnCursor(null);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        player.setGameMode(mode);
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        player.setHealth(maxHealth == null ? 20.0 : maxHealth.getValue());
        player.setFoodLevel(20);
        player.setSaturation(5f);
        player.setExhaustion(0f);
        player.setTotalExperience(0);
        player.setLevel(0);
        player.setExp(0f);
        player.setFireTicks(0);
        player.setFallDistance(0f);
        player.setRemainingAir(player.getMaximumAir());
        player.setAllowFlight(false);
        player.setFlying(false);
        player.setWalkSpeed(0.2f);
        player.setFlySpeed(0.1f);
        player.setInvisible(false);
        player.setCollidable(true);
        player.setArrowsInBody(0);
        player.updateInventory();
    }

    private void resetToSafeState(Player player) {
        prepare(player, GameMode.SURVIVAL);
    }
}
