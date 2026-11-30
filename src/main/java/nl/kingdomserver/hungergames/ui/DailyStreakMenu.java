package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.progression.DailyStreakService;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 7-dagen Daily Streak menu (/daily): klik op de huidige dag om de oplopende beloning te claimen.
 */
public final class DailyStreakMenu extends MenuHolder {

    private final DailyStreakService streaks;
    private final ConfigService config;
    private final Herald herald;
    private final UUID viewer;
    private int claimSlot = -1;

    private DailyStreakMenu(DailyStreakService streaks, ConfigService config, Herald herald, UUID viewer) {
        this.streaks = streaks;
        this.config = config;
        this.herald = herald;
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, 27, herald.render("daily.menu-title"));
    }

    public static void open(DailyStreakService streaks, ConfigService config, Herald herald, Player player) {
        if (!config.config().quests().dailyStreak().enabled()) {
            herald.send(player, "daily.disabled");
            return;
        }
        new DailyStreakMenu(streaks, config, herald, player.getUniqueId()).open(player);
    }

    @Override
    public void render() {
        inventory.clear();
        claimSlot = -1;
        List<PluginConfig.DailyStreakDay> days = config.config().quests().dailyStreak().days();
        boolean canClaim = streaks.canClaimToday(viewer);
        int nextDay = streaks.nextClaimDay(viewer);
        int currentStreak = streaks.streak(viewer);
        int cycle = Math.max(1, days.size());
        int claimedInCycle = canClaim ? nextDay - 1 : ((Math.max(1, currentStreak) - 1) % cycle) + 1;

        for (int i = 0; i < Math.min(7, days.size()); i++) {
            PluginConfig.DailyStreakDay d = days.get(i);
            int slot = 10 + i;
            boolean already = d.day() <= claimedInCycle;
            boolean ready = canClaim && d.day() == nextDay;
            if (ready) {
                claimSlot = slot;
            }
            Material mat = already ? Material.LIME_STAINED_GLASS_PANE : (ready ? Material.GOLD_BLOCK : Material.GRAY_STAINED_GLASS_PANE);
            List<Component> lore = new ArrayList<>();
            if (d.coins() > 0) lore.add(herald.parse("<gold>+" + d.coins() + " Coins"));
            if (d.points() > 0) lore.add(herald.parse("<primary>+" + d.points() + " Strijdpunten"));
            if (d.xp() > 0) lore.add(herald.parse("<aqua>+" + d.xp() + " XP"));
            if (d.keys() > 0) lore.add(herald.parse("<light_purple>+" + d.keys() + " Schatkist-sleutel"));
            if (d.boosterMinutes() > 0) lore.add(herald.parse("<aqua>2x Booster (" + d.boosterMinutes() + " min)"));
            lore.add(Component.empty());
            lore.add(herald.render(already ? "daily.claimed" : (ready ? "daily.claimable" : "daily.locked")));

            ItemStack icon = ItemStack.of(mat, Math.max(1, d.day()));
            icon.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("daily.day-title",
                    Placeholder.unparsed("day", String.valueOf(d.day())))));
            icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
            if (ready) {
                icon.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(slot, icon);
        }

        ItemStack info = ItemStack.of(Material.NETHER_STAR);
        info.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("daily.streak-info",
                Placeholder.unparsed("streak", String.valueOf(currentStreak)))));
        inventory.setItem(22, info);
    }

    @Override
    public void click(Player player, int slot) {
        if (slot == claimSlot) {
            if (streaks.claim(player)) {
                render();
            }
        }
    }
}
