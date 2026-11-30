package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.progression.CrateService;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Roulette-animatie GUI voor het openen van de Lobby Mystery Crate (/crate of fysieke kist).
 */
public final class CrateMenu extends MenuHolder {

    private final CrateService crates;
    private final Herald herald;
    private final Player player;
    private final PluginConfig.CrateReward finalReward;
    private final List<PluginConfig.CrateReward> pool;
    private BukkitTask task;
    private int step;
    private boolean granted;

    private CrateMenu(CrateService crates, Herald herald, Player player, PluginConfig.CrateReward finalReward) {
        this.crates = crates;
        this.herald = herald;
        this.player = player;
        this.finalReward = finalReward;
        this.pool = crates.rewards();
        this.inventory = Bukkit.createInventory(this, 27, herald.render("crate.menu-title"));
    }

    public static void spin(CrateService crates, Herald herald, Player player) {
        if (!crates.enabled()) {
            herald.send(player, "crate.disabled");
            return;
        }
        if (!crates.consumeKey(player)) {
            herald.send(player, "crate.no-keys");
            return;
        }
        PluginConfig.CrateReward reward = crates.rollReward();
        if (reward == null) {
            return;
        }
        CrateMenu menu = new CrateMenu(crates, herald, player, reward);
        menu.open(player);
        menu.startAnimation();
    }

    @Override
    public void render() {
        ItemStack pane = ItemStack.of(Material.BLACK_STAINED_GLASS_PANE);
        pane.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.parse("<gray> ")));
        for (int i = 0; i < 27; i++) {
            if (i < 9 || i >= 18) {
                inventory.setItem(i, pane);
            }
        }
        ItemStack marker = ItemStack.of(Material.HOPPER);
        marker.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.parse("<gold><bold>▼ PRIJS ▼")));
        inventory.setItem(4, marker);
        ItemStack markerBottom = ItemStack.of(Material.GOLD_BLOCK);
        markerBottom.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.parse("<gold><bold>▲ PRIJS ▲")));
        inventory.setItem(22, markerBottom);
    }

    private void startAnimation() {
        task = crates.tasks().timer(() -> {
            if (!player.isOnline()) {
                finish();
                return;
            }
            step++;
            if (step < 16) {
                for (int slot = 9; slot <= 17; slot++) {
                    PluginConfig.CrateReward sample = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
                    inventory.setItem(slot, iconFor(sample, false));
                }
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.9f + step * 0.04f);
            } else {
                for (int slot = 9; slot <= 17; slot++) {
                    inventory.setItem(slot, slot == 13 ? iconFor(finalReward, true) : ItemStack.of(Material.AIR));
                }
                finish();
            }
        }, 2L, 3L);
    }

    private ItemStack iconFor(PluginConfig.CrateReward reward, boolean glint) {
        Material mat = Material.matchMaterial(reward.icon().toUpperCase(Locale.ROOT));
        if (mat == null || !mat.isItem()) {
            mat = Material.CHEST;
        }
        ItemStack item = ItemStack.of(mat);
        item.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.parse(reward.name())));
        if (glint) {
            item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        return item;
    }

    private void finish() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (!granted) {
            granted = true;
            crates.grantReward(player, finalReward);
        }
    }

    @Override
    public void click(Player player, int slot) {
        // niet klikbaar tijdens draaien
    }
}
