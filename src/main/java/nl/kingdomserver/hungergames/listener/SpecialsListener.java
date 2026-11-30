package nl.kingdomserver.hungergames.listener;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.game.GameState;
import nl.kingdomserver.hungergames.game.Tribute;
import nl.kingdomserver.hungergames.special.SpecialItems;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Laat de speciale items werken: Koningskanon, Springlaarzen, Rookbom, Enterhaak, Hoorn en Geluksblok.
 * Alleen levende strijders in een lopend toernooi kunnen ze gebruiken.
 */
public final class SpecialsListener implements Listener, Runnable {

    private static final long NO_FALL_MILLIS = 6_000L;

    private final ArenaManager arenas;
    private final SpecialItems specials;
    private final Herald herald;
    private final Plugin plugin;
    private final NamespacedKey cannonShot;
    private final Map<UUID, Long> noFall = new ConcurrentHashMap<>();

    public SpecialsListener(ArenaManager arenas, SpecialItems specials, Herald herald, Plugin plugin) {
        this.arenas = arenas;
        this.specials = specials;
        this.herald = herald;
        this.plugin = plugin;
        this.cannonShot = new NamespacedKey(plugin, "cannon_shot");
    }

    private record Fighter(Game game, Tribute tribute) {
    }

    /** Een levende strijder in een toernooi dat al begonnen is. */
    private Optional<Fighter> fighter(Player player) {
        return arenas.gameOf(player)
                .filter(game -> game.state() == GameState.GRACE || game.state() == GameState.ACTIVE || game.state() == GameState.DEATHMATCH)
                .flatMap(game -> game.tribute(player.getUniqueId()).filter(Tribute::isAlive).map(tribute -> new Fighter(game, tribute)));
    }

    // ------------------------------------------------------------------ gebruiken

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !event.getAction().isRightClick()) {
            return;
        }
        ItemStack item = event.getItem();
        Optional<SpecialItems.Type> type = specials.type(item);
        if (type.isEmpty()) {
            return;
        }
        Player player = event.getPlayer();
        Optional<Fighter> fighter = fighter(player);
        switch (type.get()) {
            case KONINGSKANON -> {
                event.setCancelled(true);
                fighter.ifPresent(f -> fireCannon(player, f));
            }
            case GELUKSBLOK -> {
                event.setCancelled(true);
                fighter.ifPresent(f -> {
                    consumeOne(player);
                    f.game().extras().openLuckyBlock(player, player.getLocation().add(0, 1, 0));
                });
            }
            case HOORN -> {
                event.setCancelled(true);
                fighter.ifPresent(f -> blowHorn(player, f));
            }
            case ROOKBOM, ENTERHAAK, SPRINGLAARZEN -> {
                if (fighter.isEmpty()) {
                    event.setCancelled(true);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (specials.type(event.getItemInHand()).isPresent()) {
            event.setCancelled(true);
        }
    }

    private void consumeOne(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        hand.setAmount(hand.getAmount() - 1);
        player.getInventory().setItemInMainHand(hand.getAmount() <= 0 ? null : hand);
    }

    private void fireCannon(Player player, Fighter fighter) {
        if (!fighter.game().pvpActive()) {
            herald.actionBar(player, "special.koningskanon.no-pvp");
            return;
        }
        consumeOne(player);
        Location eye = player.getEyeLocation();
        Snowball ball = player.launchProjectile(Snowball.class, eye.getDirection().multiply(2.8));
        ball.setItem(ItemStack.of(Material.FIRE_CHARGE));
        ball.setGravity(false);
        ball.getPersistentDataContainer().set(cannonShot, PersistentDataType.BYTE, (byte) 1);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (ball.isValid()) {
                ball.remove();
            }
        }, 60L);
        player.getWorld().spawnParticle(Particle.EXPLOSION, eye.add(eye.getDirection()), 2);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.7f);
        fighter.game().services().quests().record(player, nl.kingdomserver.hungergames.config.PluginConfig.QuestType.SPECIAL_USED, 1, null);
        herald.broadcast(fighter.game().onlinePlayers(), "special.koningskanon.fired",
                Placeholder.component("player", fighter.game().displayName(fighter.tribute())));
    }

    private void blowHorn(Player player, Fighter fighter) {
        consumeOne(player);
        int seconds = fighter.game().settings().specials().hornSeconds();
        for (Tribute other : fighter.game().alive()) {
            Player target = other.player();
            if (target != null && other != fighter.tribute() && !fighter.game().sameTeam(fighter.tribute(), other)) {
                target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, seconds * 20, 0));
            }
        }
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_GOAT_HORN_SOUND_0, 4f, 1f);
        fighter.game().services().quests().record(player, nl.kingdomserver.hungergames.config.PluginConfig.QuestType.SPECIAL_USED, 1, null);
        herald.broadcast(fighter.game().onlinePlayers(), "special.hoorn.blown",
                Placeholder.component("player", fighter.game().displayName(fighter.tribute())),
                Placeholder.unparsed("seconds", String.valueOf(seconds)));
    }

    @EventHandler
    public void onHit(ProjectileHitEvent event) {
        Projectile projectile = event.getEntity();
        if (!(projectile.getShooter() instanceof Player shooter)) {
            return;
        }
        Location at = event.getHitEntity() != null ? event.getHitEntity().getLocation()
                : event.getHitBlock() != null ? event.getHitBlock().getLocation().add(0.5, 1, 0.5) : projectile.getLocation();
        if (projectile.getPersistentDataContainer().has(cannonShot)) {
            at.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
            at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.8f);
            if (event.getHitEntity() instanceof Player victim) {
                fighter(shooter).ifPresent(f -> {
                    double damage = f.game().settings().specials().cannonDamage();
                    victim.damage(damage, shooter);
                    herald.actionBar(shooter, "special.koningskanon.hit", Placeholder.unparsed("player", victim.getName()),
                            Placeholder.unparsed("hearts", String.valueOf((int) Math.round(damage / 2))));
                });
            } else {
                herald.actionBar(shooter, "special.koningskanon.missed");
            }
            projectile.remove();
            return;
        }
        if (projectile instanceof Snowball snowball && specials.is(snowball.getItem(), SpecialItems.Type.ROOKBOM)) {
            fighter(shooter).ifPresent(f -> {
                smoke(f.game(), at);
                f.game().services().quests().record(shooter, nl.kingdomserver.hungergames.config.PluginConfig.QuestType.SPECIAL_USED, 1, null);
            });
        }
    }

    private void smoke(Game game, Location at) {
        double radius = game.settings().specials().smokeRadius();
        int seconds = game.settings().specials().smokeSeconds();
        at.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at, 120, radius / 2, 1.2, radius / 2, 0.02);
        at.getWorld().playSound(at, Sound.BLOCK_FIRE_EXTINGUISH, 1.5f, 0.6f);
        for (Tribute tribute : game.alive()) {
            Player player = tribute.player();
            if (player != null && player.getWorld().equals(at.getWorld()) && player.getLocation().distance(at) <= radius) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, seconds * 20, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, seconds * 20, 0));
            }
        }
    }

    // ------------------------------------------------------------------ enterhaak

    @EventHandler(ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        PlayerFishEvent.State state = event.getState();
        if (state != PlayerFishEvent.State.IN_GROUND && state != PlayerFishEvent.State.REEL_IN) {
            return;
        }
        Player player = event.getPlayer();
        EquipmentSlot hand = event.getHand() == null ? EquipmentSlot.HAND : event.getHand();
        ItemStack rod = player.getInventory().getItem(hand);
        if (!specials.is(rod, SpecialItems.Type.ENTERHAAK) || fighter(player).isEmpty()) {
            return;
        }
        Location hook = event.getHook().getLocation();
        Block below = hook.clone().subtract(0, 0.3, 0).getBlock();
        if (state == PlayerFishEvent.State.REEL_IN && !below.getType().isSolid()) {
            return;
        }
        Vector pull = hook.toVector().subtract(player.getLocation().toVector());
        double distance = pull.length();
        if (distance < 2) {
            return;
        }
        Vector velocity = pull.normalize().multiply(Math.min(2.4, 0.35 + distance * 0.12));
        velocity.setY(Math.max(0.45, Math.min(1.2, velocity.getY() + 0.45)));
        player.setVelocity(velocity);
        noFall.put(player.getUniqueId(), System.currentTimeMillis() + NO_FALL_MILLIS);
        int left = specials.useCharge(rod);
        player.getInventory().setItem(hand, left <= 0 ? null : rod);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1f, 0.6f);
        fighter(player).ifPresent(f -> f.game().services().quests().record(player, nl.kingdomserver.hungergames.config.PluginConfig.QuestType.SPECIAL_USED, 1, null));
    }

    // ------------------------------------------------------------------ springlaarzen

    /** Elke paar ticks: wie de laarzen draagt en op de grond staat, mag een dubbele sprong maken. */
    @Override
    public void run() {
        for (Game game : arenas.games()) {
            for (Tribute tribute : game.alive()) {
                Player player = tribute.player();
                if (player == null || player.getGameMode() != GameMode.SURVIVAL) {
                    continue;
                }
                boolean boots = fighter(player).isPresent() && specials.is(player.getInventory().getBoots(), SpecialItems.Type.SPRINGLAARZEN)
                        && specials.charges(player.getInventory().getBoots()) > 0;
                if (boots && standing(player) && !player.getAllowFlight()) {
                    player.setAllowFlight(true);
                } else if (!boots && player.getAllowFlight()) {
                    player.setAllowFlight(false);
                    player.setFlying(false);
                }
            }
        }
        long now = System.currentTimeMillis();
        noFall.values().removeIf(until -> until < now);
    }

    private static boolean standing(Player player) {
        return player.getLocation().subtract(0, 0.1, 0).getBlock().getType().isSolid();
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDoubleJump(PlayerToggleFlightEvent event) {
        Player player = event.getPlayer();
        ItemStack boots = player.getInventory().getBoots();
        if (player.getGameMode() != GameMode.SURVIVAL || !specials.is(boots, SpecialItems.Type.SPRINGLAARZEN) || fighter(player).isEmpty()) {
            return;
        }
        event.setCancelled(true);
        player.setFlying(false);
        player.setAllowFlight(false);
        if (specials.charges(boots) <= 0) {
            return;
        }
        Vector direction = player.getLocation().getDirection().setY(0);
        if (direction.lengthSquared() > 0) {
            direction.normalize().multiply(0.6);
        }
        player.setVelocity(direction.setY(1.1));
        noFall.put(player.getUniqueId(), System.currentTimeMillis() + NO_FALL_MILLIS);
        int left = specials.useCharge(boots);
        player.getInventory().setBoots(boots);
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 15, 0.3, 0.1, 0.3, 0.02);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BAT_TAKEOFF, 1f, 1.2f);
        herald.actionBar(player, "special.springlaarzen.jumped", Placeholder.unparsed("charges", String.valueOf(left)));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && event.getEntity() instanceof Player player
                && noFall.remove(player.getUniqueId()) != null) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ gelukskisten op de kaart

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.SPONGE) {
            return;
        }
        Optional<Game> game = arenas.gameByWorld(block.getWorld());
        if (game.isEmpty() || !game.get().extras().isLuckyBlock(block)) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (fighter(player).isPresent()) {
            game.get().extras().breakLuckyBlock(player, block);
        }
    }
}
