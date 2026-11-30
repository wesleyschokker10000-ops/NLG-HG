package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.quest.QuestPeriods;
import nl.kingdomserver.hungergames.quest.QuestService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.TimeFormat;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * "Opdrachten": bovenste rij de dagelijkse (rechtsklik om te rerollen!), onderste rij de wekelijkse,
 * plus Alles-Klaar Bonus kisten aan de rechterkant.
 */
public final class QuestMenu extends MenuHolder {

    private static final int BAR_LENGTH = 10;

    private final QuestService quests;
    private final Herald herald;
    private final UUID viewer;
    private final Map<Integer, QuestService.ActiveQuest> questSlots = new HashMap<>();

    public QuestMenu(QuestService quests, Herald herald, UUID viewer) {
        this.quests = quests;
        this.herald = herald;
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, 27, herald.render("quest.menu-title"));
    }

    @Override
    public void render() {
        inventory.clear();
        questSlots.clear();
        ZonedDateTime now = ZonedDateTime.now();
        inventory.setItem(0, header(Material.CLOCK, "quest.daily-header",
                (int) QuestPeriods.untilDailyReset(now).toSeconds()));
        inventory.setItem(18, header(Material.RECOVERY_COMPASS, "quest.weekly-header",
                (int) QuestPeriods.untilWeeklyReset(now).toSeconds()));

        List<QuestService.ActiveQuest> all = quests.active(viewer);
        int dailySlot = 2;
        int weeklySlot = 20;
        int dailyDone = 0, dailyTotal = 0, weeklyDone = 0, weeklyTotal = 0;
        for (QuestService.ActiveQuest quest : all) {
            boolean done = quests.progress(viewer, quest).done();
            if (quest.weekly()) {
                weeklyTotal++;
                if (done) weeklyDone++;
                if (weeklySlot < 26) {
                    inventory.setItem(weeklySlot, icon(quest));
                    questSlots.put(weeklySlot, quest);
                    weeklySlot++;
                }
            } else {
                dailyTotal++;
                if (done) dailyDone++;
                if (dailySlot < 8) {
                    inventory.setItem(dailySlot, icon(quest));
                    questSlots.put(dailySlot, quest);
                    dailySlot++;
                }
            }
        }
        inventory.setItem(8, bonusIcon(false, dailyDone, dailyTotal));
        inventory.setItem(26, bonusIcon(true, weeklyDone, weeklyTotal));
    }

    private ItemStack bonusIcon(boolean weekly, int done, int total) {
        boolean claimed = quests.hasBonus(viewer, weekly);
        PluginConfig.QuestBonus bonus = quests.bonusConfig(weekly);
        List<Component> lore = new ArrayList<>();
        lore.add(herald.render(claimed ? "quest.bonus-done" : "quest.bonus-progress",
                Placeholder.unparsed("done", String.valueOf(done)),
                Placeholder.unparsed("total", String.valueOf(total))));
        lore.add(herald.render("quest.reward",
                Placeholder.unparsed("coins", String.valueOf(bonus.coins())),
                Placeholder.unparsed("points", String.valueOf(bonus.points())),
                Placeholder.unparsed("xp", String.valueOf(bonus.xp()))));
        ItemStack item = ItemStack.of(claimed ? Material.LIME_SHULKER_BOX : (weekly ? Material.ENDER_CHEST : Material.CHEST));
        item.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render(weekly ? "quest.bonus-weekly-name" : "quest.bonus-daily-name")));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
        if (claimed) {
            item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        return item;
    }

    private ItemStack header(Material material, String key, int seconds) {
        ItemStack item = ItemStack.of(material);
        item.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.render(key)));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(ItemFactory.plain(
                herald.render("quest.reset-in", Placeholder.unparsed("time", TimeFormat.spoken(seconds)))))));
        return item;
    }

    private ItemStack icon(QuestService.ActiveQuest quest) {
        QuestService.Progress progress = quests.progress(viewer, quest);
        int goal = quest.definition().goal();
        int filled = (int) Math.floor(BAR_LENGTH * Math.min(1.0, progress.value() / (double) goal));
        List<Component> lore = new ArrayList<>();
        lore.add(herald.render("quest.progress",
                Placeholder.unparsed("value", String.valueOf(progress.value())),
                Placeholder.unparsed("goal", String.valueOf(goal)),
                Placeholder.unparsed("bar", "|".repeat(filled)),
                Placeholder.unparsed("rest", "|".repeat(BAR_LENGTH - filled))));
        lore.add(herald.render("quest.reward",
                Placeholder.unparsed("coins", String.valueOf(quest.definition().coins())),
                Placeholder.unparsed("points", String.valueOf(quest.definition().points())),
                Placeholder.unparsed("xp", String.valueOf(quest.definition().xp()))));
        lore.add(Component.empty());
        lore.add(herald.render(progress.done() ? "quest.status-done" : "quest.status-open"));
        if (!quest.weekly() && !progress.done()) {
            lore.add(quests.hasFreeReroll(viewer)
                    ? herald.render("quest.reroll-hint-free")
                    : herald.render("quest.reroll-hint-paid", Placeholder.unparsed("cost", String.valueOf(quests.rerollCost()))));
        }
        ItemStack item = ItemStack.of(progress.done() ? Material.LIME_DYE : quest.weekly() ? Material.BOOK : Material.PAPER);
        item.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(quests.name(quest.definition())));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
        if (progress.done()) {
            item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        return item;
    }

    @Override
    public void click(Player player, int slot) {
        // standaard klik doet niets; rechtsklik op daily rerollt
    }

    @Override
    public void click(Player player, int slot, ClickType type) {
        QuestService.ActiveQuest target = questSlots.get(slot);
        if (target != null && !target.weekly() && type.isRightClick()) {
            if (quests.rerollDaily(player, target)) {
                render();
            }
        }
    }

    public static void open(QuestService quests, Herald herald, Player player) {
        if (!quests.enabled()) {
            herald.send(player, "quest.disabled");
            return;
        }
        new QuestMenu(quests, herald, player.getUniqueId()).open(player);
    }
}
