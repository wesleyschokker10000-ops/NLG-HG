package nl.kingdomserver.hungergames.player;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Alles van een speler dat het Toernooi aanraakt: inventory, XP, gamemode, gezondheid,
 * honger, effecten en locatie. Wordt als bytes in de database bewaard zodat het ook
 * na een crash hersteld kan worden.
 */
public final class PlayerSnapshot {

    private static final int FORMAT_VERSION = 1;

    private final String worldName;
    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final float pitch;
    private final GameMode gameMode;
    private final ItemStack[] contents;
    private final int level;
    private final float exp;
    private final int totalExperience;
    private final double health;
    private final int foodLevel;
    private final float saturation;
    private final float exhaustion;
    private final int fireTicks;
    private final int remainingAir;
    private final boolean allowFlight;
    private final boolean flying;
    private final float walkSpeed;
    private final float flySpeed;
    private final boolean invisible;
    private final List<PotionEffect> effects;

    private PlayerSnapshot(String worldName, double x, double y, double z, float yaw, float pitch, GameMode gameMode,
                           ItemStack[] contents, int level, float exp, int totalExperience, double health, int foodLevel,
                           float saturation, float exhaustion, int fireTicks, int remainingAir, boolean allowFlight,
                           boolean flying, float walkSpeed, float flySpeed, boolean invisible, List<PotionEffect> effects) {
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.gameMode = gameMode;
        this.contents = contents;
        this.level = level;
        this.exp = exp;
        this.totalExperience = totalExperience;
        this.health = health;
        this.foodLevel = foodLevel;
        this.saturation = saturation;
        this.exhaustion = exhaustion;
        this.fireTicks = fireTicks;
        this.remainingAir = remainingAir;
        this.allowFlight = allowFlight;
        this.flying = flying;
        this.walkSpeed = walkSpeed;
        this.flySpeed = flySpeed;
        this.invisible = invisible;
        this.effects = effects;
    }

    public static PlayerSnapshot capture(Player player) {
        Location location = player.getLocation();
        ItemStack[] raw = player.getInventory().getContents();
        ItemStack[] contents = new ItemStack[raw.length];
        for (int i = 0; i < raw.length; i++) {
            contents[i] = raw[i] == null ? null : raw[i].clone();
        }
        return new PlayerSnapshot(
                location.getWorld().getName(), location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch(),
                player.getGameMode(), contents,
                player.getLevel(), player.getExp(), player.getTotalExperience(),
                player.getHealth(), player.getFoodLevel(), player.getSaturation(), player.getExhaustion(),
                Math.max(0, player.getFireTicks()), player.getRemainingAir(),
                player.getAllowFlight(), player.isFlying(), player.getWalkSpeed(), player.getFlySpeed(),
                player.isInvisible(), new ArrayList<>(player.getActivePotionEffects()));
    }

    /** Zet de speler terug zoals hij was (zonder teleport). */
    public void apply(Player player) {
        FreezeEffect.clear(player);
        player.setGameMode(gameMode);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        player.getInventory().clear();
        ItemStack[] restored = new ItemStack[player.getInventory().getSize()];
        System.arraycopy(contents, 0, restored, 0, Math.min(contents.length, restored.length));
        player.getInventory().setContents(restored);
        player.setTotalExperience(totalExperience);
        player.setLevel(level);
        player.setExp(Math.max(0f, Math.min(exp, 0.9999f)));
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        double max = maxHealth == null ? 20.0 : maxHealth.getValue();
        player.setHealth(Math.max(0.5, Math.min(health, max)));
        player.setFoodLevel(foodLevel);
        player.setSaturation(saturation);
        player.setExhaustion(exhaustion);
        player.setFireTicks(fireTicks);
        player.setRemainingAir(remainingAir);
        player.setFallDistance(0f);
        player.setAllowFlight(allowFlight || gameMode == GameMode.CREATIVE || gameMode == GameMode.SPECTATOR);
        if (player.getAllowFlight()) {
            player.setFlying(flying);
        }
        player.setWalkSpeed(walkSpeed);
        player.setFlySpeed(flySpeed);
        player.setInvisible(invisible);
        player.setCollidable(true);
        player.addPotionEffects(effects);
        player.updateInventory();
    }

    /** De locatie waar de speler stond, of null als die wereld niet meer bestaat. */
    public Location location() {
        World world = Bukkit.getWorld(worldName);
        return world == null ? null : new Location(world, x, y, z, yaw, pitch);
    }

    public byte[] toBytes() {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(FORMAT_VERSION);
            out.writeUTF(worldName);
            out.writeDouble(x);
            out.writeDouble(y);
            out.writeDouble(z);
            out.writeFloat(yaw);
            out.writeFloat(pitch);
            out.writeUTF(gameMode.name());
            ItemStack[] safe = new ItemStack[contents.length];
            for (int i = 0; i < contents.length; i++) {
                safe[i] = contents[i] == null ? ItemStack.empty() : contents[i];
            }
            byte[] items = ItemStack.serializeItemsAsBytes(safe);
            out.writeInt(items.length);
            out.write(items);
            out.writeInt(level);
            out.writeFloat(exp);
            out.writeInt(totalExperience);
            out.writeDouble(health);
            out.writeInt(foodLevel);
            out.writeFloat(saturation);
            out.writeFloat(exhaustion);
            out.writeInt(fireTicks);
            out.writeInt(remainingAir);
            out.writeBoolean(allowFlight);
            out.writeBoolean(flying);
            out.writeFloat(walkSpeed);
            out.writeFloat(flySpeed);
            out.writeBoolean(invisible);
            out.writeInt(effects.size());
            for (PotionEffect effect : effects) {
                out.writeUTF(effect.getType().getKey().toString());
                out.writeInt(effect.getDuration());
                out.writeInt(effect.getAmplifier());
                out.writeBoolean(effect.isAmbient());
                out.writeBoolean(effect.hasParticles());
                out.writeBoolean(effect.hasIcon());
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Kon spelerstatus niet serialiseren", ex);
        }
    }

    public static PlayerSnapshot fromBytes(byte[] data) throws IOException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            int version = in.readInt();
            if (version != FORMAT_VERSION) {
                throw new IOException("Onbekende snapshotversie " + version);
            }
            String world = in.readUTF();
            double x = in.readDouble();
            double y = in.readDouble();
            double z = in.readDouble();
            float yaw = in.readFloat();
            float pitch = in.readFloat();
            GameMode gameMode = GameMode.valueOf(in.readUTF());
            byte[] items = new byte[in.readInt()];
            in.readFully(items);
            ItemStack[] contents = ItemStack.deserializeItemsFromBytes(items);
            int level = in.readInt();
            float exp = in.readFloat();
            int total = in.readInt();
            double health = in.readDouble();
            int food = in.readInt();
            float saturation = in.readFloat();
            float exhaustion = in.readFloat();
            int fire = in.readInt();
            int air = in.readInt();
            boolean allowFlight = in.readBoolean();
            boolean flying = in.readBoolean();
            float walk = in.readFloat();
            float fly = in.readFloat();
            boolean invisible = in.readBoolean();
            int effectCount = in.readInt();
            List<PotionEffect> effects = new ArrayList<>(effectCount);
            for (int i = 0; i < effectCount; i++) {
                String key = in.readUTF();
                int duration = in.readInt();
                int amplifier = in.readInt();
                boolean ambient = in.readBoolean();
                boolean particles = in.readBoolean();
                boolean icon = in.readBoolean();
                NamespacedKey namespacedKey = NamespacedKey.fromString(key);
                PotionEffectType type = namespacedKey == null ? null
                        : RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT).get(namespacedKey);
                if (type != null) {
                    effects.add(new PotionEffect(type, duration, amplifier, ambient, particles, icon));
                }
            }
            return new PlayerSnapshot(world, x, y, z, yaw, pitch, gameMode, contents, level, exp, total, health, food,
                    saturation, exhaustion, fire, air, allowFlight, flying, walk, fly, invisible, effects);
        }
    }
}
