package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.progression.BattlePassService;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * De gratis Seizoens-Kroonpas GUI (/pas): 15 tiers per pagina met klikbaar claimen.
 */
public final class BattlePassMenu extends MenuHolder {

    private static final int PER_PAGE = 15;

    private final BattlePassService pass;
    private final Herald herald;
    private final UUID viewer;
    private int page;

    private BattlePassMenu(BattlePassService pass, Herald herald, UUID viewer, int page) {
        this.pass = pass;
        this.herald = herald;
        this.viewer = viewer;
        this.page = page;
        this.inventory = Bukkit.createInventory(this, 36, herald.render("pass.menu-title",
                Placeholder.unparsed("season", pass.currentSeason())));
    }

    public static void open(BattlePassService pass, Herald herald, Player player) {
        if (!pass.enabled()) {
            herald.send(player, "pass.disabled");
            return;
        }
        new BattlePassMenu(pass, herald, player.getUniqueId(), 0).open(player);
    }

    @Override
    public void render() {
        inventory.clear();
        int maxTiers = pass.maxTiers();
        int unlocked = pass.unlockedTier(viewer);
        int totalXp = pass.levels().totalXp(viewer);
        int start = page * PER_PAGE + 1;
        int end = Math.min(maxTiers, start + PER_PAGE - 1);

        int slot = 0;
        for (int tier = start; tier <= end; tier++) {
            BattlePassService.TierReward reward = pass.rewardFor(tier);
            boolean isClaimed = pass.isClaimed(viewer, tier);
            boolean isReady = tier <= unlocked && !isClaimed;
            Material mat = isClaimed ? Material.LIME_STAINED_GLASS_PANE : (isReady ? reward.icon() : Material.GRAY_STAINED_GLASS_PANE);
            List<Component> lore = new ArrayList<>();
            lore.add(herald.parse("<parchment>" + reward.description()));
            lore.add(Component.empty());
            if (isClaimed) {
                lore.add(herald.render("pass.status-claimed"));
            } else if (isReady) {
                lore.add(herald.render("pass.status-ready"));
            } else {
                lore.add(herald.render("pass.status-locked",
                        Placeholder.unparsed("xp", String.valueOf(totalXp)),
                        Placeholder.unparsed("needed", String.valueOf(pass.xpForTier(tier)))));
            }
            ItemStack item = ItemStack.of(mat, Math.min(64, tier));
            item.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("pass.tier-title",
                    Placeholder.unparsed("tier", String.valueOf(tier)))));
            item.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
            if (isReady) {
                item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(slot++, item);
        }

        if (page > 0) {
            ItemStack prev = ItemStack.of(Material.ARROW);
            prev.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("pass.page-prev")));
            inventory.setItem(27, prev);
        }
        ItemStack info = ItemStack.of(Material.GOLDEN_HELMET);
        info.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.parse("<primary>Jouw Tier: <white>" + unlocked + "/" + maxTiers)));
        inventory.setItem(31, info);

        if (end < maxTiers) {
            ItemStack next = ItemStack.of(Material.ARROW);
            next.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render("pass.page-next")));
            inventory.setItem(35, next);
        }
    }

    @Override
    public void click(Player player, int slot) {
        if (slot == 27 && page > 0) {
            page--;
            render();
            return;
        }
        if (slot == 35 && (page + 1) * PER_PAGE < pass.maxTiers()) {
            page++;
            render();
            return;
        }
        if (slot >= 0 && slot < PER_PAGE) {
            int tier = page * PER_PAGE + slot + 1;
            if (tier <= pass.maxTiers() && pass.claim(player, tier)) {
                render();
            }
        }
    }
}
