package nl.kingdomserver.hungergames.listener;

import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.cosmetic.CosmeticCategory;
import nl.kingdomserver.hungergames.cosmetic.CosmeticService;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.ui.CosmeticCategoryMenu;
import nl.kingdomserver.hungergames.ui.HotbarItems;
import nl.kingdomserver.hungergames.ui.LobbyShopMenu;
import nl.kingdomserver.hungergames.ui.LobbyUi;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

/**
 * Beschermt de lobby (schade uit, honger uit, void-opvang) en verwerkt de Lobby Winkel & Arrow Trails hotbar-items.
 */
public final class LobbyListener implements Listener {

    private final ArenaManager arenas;
    private final ConfigService config;
    private final LobbyUi lobbyUi;
    private final HotbarItems items;
    private final CosmeticService cosmetics;
    private final CoinService coins;
    private final Herald herald;
    private final SoundPalette sounds;

    public LobbyListener(ArenaManager arenas, ConfigService config, LobbyUi lobbyUi, HotbarItems items,
                         CosmeticService cosmetics, CoinService coins, Herald herald, SoundPalette sounds) {
        this.arenas = arenas;
        this.config = config;
        this.lobbyUi = lobbyUi;
        this.items = items;
        this.cosmetics = cosmetics;
        this.coins = coins;
        this.herald = herald;
        this.sounds = sounds;
    }

    private boolean isLobbyItem(ItemStack item) {
        Optional<HotbarItems.Type> type = items.type(item);
        return type.filter(t -> t == HotbarItems.Type.LOBBY_SHOP || t == HotbarItems.Type.ARROW_TRAILS).isPresent();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!config.config().lobby().disableDamage()) {
            return;
        }
        if (event instanceof EntityDamageByEntityEvent byEntity) {
            Player attacker = GameplayListener.attacker(byEntity.getDamager());
            if (attacker != null && lobbyUi.inLobby(attacker)) {
                event.setCancelled(true);
                return;
            }
        }
        if (!(event.getEntity() instanceof Player victim) || !lobbyUi.inLobby(victim)) {
            return;
        }
        event.setCancelled(true);
        if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
            Location spawn = arenas.spawn(config.config().spawnWaitingRoom());
            if (spawn != null) {
                victim.teleport(spawn);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        if (!config.config().lobby().disableHunger()) {
            return;
        }
        if (event.getEntity() instanceof Player player && lobbyUi.inLobby(player)) {
            if (event.getFoodLevel() < 20) {
                event.setCancelled(true);
                player.setFoodLevel(20);
                player.setSaturation(20f);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() == Action.PHYSICAL) {
            return;
        }
        Optional<HotbarItems.Type> type = items.type(event.getItem());
        if (type.isEmpty()) {
            return;
        }
        if (type.get() == HotbarItems.Type.LOBBY_SHOP) {
            event.setCancelled(true);
            if (event.getAction().isRightClick()) {
                LobbyShopMenu.open(cosmetics, coins, herald, sounds, event.getPlayer());
            }
        } else if (type.get() == HotbarItems.Type.ARROW_TRAILS) {
            event.setCancelled(true);
            if (event.getAction().isRightClick()) {
                CosmeticCategoryMenu.open(CosmeticCategory.ARROW_TRAIL, cosmetics, coins, herald, sounds, event.getPlayer());
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDrop(PlayerDropItemEvent event) {
        if (isLobbyItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (isLobbyItem(event.getMainHandItem()) || isLobbyItem(event.getOffHandItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent event) {
        boolean hotbarSwap = event.getHotbarButton() >= 0
                && isLobbyItem(event.getWhoClicked().getInventory().getItem(event.getHotbarButton()));
        if (isLobbyItem(event.getCurrentItem()) || isLobbyItem(event.getCursor()) || hotbarSwap) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(this::isLobbyItem);
    }
}
