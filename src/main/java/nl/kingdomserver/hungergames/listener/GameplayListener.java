package nl.kingdomserver.hungergames.listener;

import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.arena.BlockPos;
import nl.kingdomserver.hungergames.command.Permissions;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.game.Tribute;
import nl.kingdomserver.hungergames.theme.EffectPalette;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.ui.HotbarItems;
import nl.kingdomserver.hungergames.ui.QuestMenu;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectTypeCategory;
import org.bukkit.projectiles.ProjectileSource;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Schade, sterven, honger, beweging en teleports van strijders.
 */
public final class GameplayListener implements Listener {

    private final ArenaManager arenas;
    private final Herald herald;
    private final EffectPalette effects;
    private final HotbarItems items;

    public GameplayListener(ArenaManager arenas, Herald herald, EffectPalette effects, HotbarItems items) {
        this.arenas = arenas;
        this.herald = herald;
        this.effects = effects;
        this.items = items;
    }

    private record Participant(Game game, Tribute tribute) {
    }

    private Optional<Participant> participant(Player player) {
        return arenas.gameOf(player).flatMap(game -> game.tribute(player.getUniqueId()).map(tribute -> new Participant(game, tribute)));
    }

    /** De speler achter een aanval: direct, met een projectiel, TNT of een drankwolk. */
    static Player attacker(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        if (damager instanceof TNTPrimed tnt && tnt.getSource() instanceof Player source) {
            return source;
        }
        if (damager instanceof AreaEffectCloud cloud) {
            ProjectileSource source = cloud.getSource();
            if (source instanceof Player player) {
                return player;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ schade

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Player attacker = null;
        if (event instanceof EntityDamageByEntityEvent byEntity) {
            if (effects.isCeremonial(byEntity.getDamager())) {
                event.setCancelled(true);
                return;
            }
            attacker = attacker(byEntity.getDamager());
            if (attacker != null) {
                Optional<Participant> source = participant(attacker);
                if (source.isPresent() && (!source.get().tribute().isAlive() || !source.get().game().state().isInGame())) {
                    // Toeschouwers en wachtenden kunnen niets verwonden.
                    event.setCancelled(true);
                    return;
                }
            }
        }
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Optional<Participant> target = participant(victim);
        if (target.isEmpty()) {
            return;
        }
        Game game = target.get().game();
        Tribute tribute = target.get().tribute();
        if (game.invulnerable(tribute)) {
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                Location safe = game.safeSpot(tribute);
                if (safe != null) {
                    game.teleport(victim, safe);
                }
            }
            return;
        }
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        Optional<Tribute> attackingTribute = game.tribute(attacker.getUniqueId());
        if (attackingTribute.isEmpty()) {
            event.setCancelled(true);
            return;
        }
        if (!game.pvpActive()) {
            event.setCancelled(true);
            herald.actionBar(attacker, "grace.no-pvp");
            return;
        }
        if (game.sameTeam(tribute, attackingTribute.get())) {
            event.setCancelled(true);
            herald.actionBar(attacker, "kingdom.friendly-fire");
            return;
        }
        boolean bow = event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof org.bukkit.entity.AbstractArrow;
        game.recordHit(tribute, attackingTribute.get(), bow, event.getFinalDamage());
    }

    /** Dodelijke schade wordt opgevangen: geen doodsscherm, de strijder wordt direct Toeschouwer. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLethalDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Optional<Participant> target = participant(victim);
        if (target.isEmpty() || !target.get().tribute().isAlive() || target.get().game().invulnerable(target.get().tribute())) {
            return;
        }
        if (event.getFinalDamage() < victim.getHealth() + victim.getAbsorptionAmount() || holdsTotem(victim)) {
            return;
        }
        event.setCancelled(true);
        target.get().game().lethalDamage(victim);
    }

    private static boolean holdsTotem(Player player) {
        return player.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || player.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
    }

    /** Gifdrankjes raken geen bondgenoten, en niemand tijdens de wapenstilstand. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent event) {
        if (!(event.getPotion().getShooter() instanceof Player thrower) || !harmful(event.getPotion().getEffects())) {
            return;
        }
        for (LivingEntity entity : event.getAffectedEntities()) {
            if (entity instanceof Player target && shielded(thrower, target)) {
                event.setIntensity(entity, 0);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCloud(AreaEffectCloudApplyEvent event) {
        if (!(event.getEntity().getSource() instanceof Player thrower)) {
            return;
        }
        List<PotionEffect> effects = new ArrayList<>(event.getEntity().getCustomEffects());
        if (event.getEntity().getBasePotionType() != null) {
            effects.addAll(event.getEntity().getBasePotionType().getPotionEffects());
        }
        if (harmful(effects)) {
            event.getAffectedEntities().removeIf(entity -> entity instanceof Player target && shielded(thrower, target));
        }
    }

    private static boolean harmful(Collection<PotionEffect> effects) {
        for (PotionEffect effect : effects) {
            if (effect.getType().getCategory() == PotionEffectTypeCategory.HARMFUL) {
                return true;
            }
        }
        return false;
    }

    /** Moet dit doelwit beschermd worden tegen een schadelijk drankje van deze werper? */
    private boolean shielded(Player thrower, Player target) {
        if (thrower.equals(target)) {
            return false;
        }
        Optional<Participant> victim = participant(target);
        if (victim.isEmpty()) {
            return participant(thrower).isPresent();
        }
        Game game = victim.get().game();
        if (game.invulnerable(victim.get().tribute())) {
            return true;
        }
        Optional<Tribute> attacker = game.tribute(thrower.getUniqueId());
        return attacker.isEmpty() || !attacker.get().isAlive() || !game.pvpActive()
                || game.sameTeam(victim.get().tribute(), attacker.get());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        arenas.gameOf(player).ifPresent(game -> game.handleDeath(player, event));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        arenas.gameOf(player).ifPresent(game -> {
            Location location = game.respawnLocation(player);
            if (location != null) {
                event.setRespawnLocation(location);
            }
            game.handleRespawn(player);
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player) {
            participant(player).ifPresent(found -> {
                if (found.game().invulnerable(found.tribute()) && event.getFoodLevel() < player.getFoodLevel()) {
                    event.setCancelled(true);
                }
            });
        }
    }

    // ------------------------------------------------------------------ beweging en teleport

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedPosition()) {
            return;
        }
        Player player = event.getPlayer();
        arenas.gameOf(player).ifPresent(game -> {
            Location corrected = game.constrainMove(player, event.getTo());
            if (corrected != null) {
                event.setTo(corrected);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        Optional<Participant> found = participant(player);
        if (found.isEmpty()) {
            return;
        }
        Game game = found.get().game();
        Tribute tribute = found.get().tribute();
        if (game.isTeleportAllowed(player.getUniqueId()) || tribute.status() == Tribute.Status.JOINING) {
            return;
        }
        Location to = event.getTo();
        if (game.state().isLobby()) {
            Location waiting = game.arena().waitingRoom();
            int radius = game.settings().waitingRadius();
            if (waiting != null && to.getWorld().equals(waiting.getWorld()) && to.distanceSquared(waiting) <= (double) radius * radius) {
                return;
            }
            game.leave(player, Game.LeaveReason.TELEPORTED);
            return;
        }
        if (game.world() != null && to.getWorld().equals(game.world())) {
            return;
        }
        if (Permissions.has(player, Permissions.BYPASS)) {
            game.leave(player, Game.LeaveReason.TELEPORTED);
            return;
        }
        event.setCancelled(true);
        herald.send(player, "command.blocked");
    }

    // ------------------------------------------------------------------ kisten en hotbar-items

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        InventoryHolder holder = event.getInventory().getHolder(false);
        if (!(holder instanceof org.bukkit.block.Container) && !(holder instanceof org.bukkit.block.DoubleChest)) {
            return;
        }
        Location location = event.getInventory().getLocation();
        if (location != null) {
            arenas.gameOf(player).ifPresent(game -> game.chestOpened(player, BlockPos.of(location)));
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUseItem(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() == Action.PHYSICAL) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        Optional<HotbarItems.Type> type = items.type(item);
        if (type.isEmpty()) {
            return;
        }
        Optional<Game> game = arenas.gameOf(player);
        if (game.isEmpty()) {
            return;
        }
        event.setCancelled(true);
        switch (type.get()) {
            case KINGDOM_SELECTOR -> game.get().openKingdomMenu(player);
            case LEAVE -> game.get().leave(player, Game.LeaveReason.COMMAND);
            case SPECTATOR_COMPASS -> game.get().openSpectatorMenu(player);
            case KIT_SELECTOR -> game.get().openKitMenu(player);
            case OPTION_VOTE -> game.get().openOptionMenu(player);
            case ABILITY -> game.get().useAbility(player);
            case QUESTS -> QuestMenu.open(game.get().services().quests(), herald, player);
            case CROWN, MAP_SELECTOR, TRACKER, LOBBY_SHOP, ARROW_TRAILS -> {
                // geen klik-actie in de game: lobby-items worden door LobbyListener en MapVoteListener afgehandeld
            }
        }
    }
}
