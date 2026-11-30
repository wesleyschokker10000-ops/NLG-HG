package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.progression.AchievementService;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Overzicht van alle eenmalige en getierde Prestaties (/prestaties).
 */
public final class AchievementMenu extends MenuHolder {

    private static final int BAR_LENGTH = 10;

    private final AchievementService achievements;
    private final Herald herald;
    private final UUID viewer;

    private AchievementMenu(AchievementService achievements, Herald herald, UUID viewer) {
        this.achievements = achievements;
        this.herald = herald;
        this.viewer = viewer;
        int total = achievements.all().size();
        int done = achievements.completedCount(viewer);
        int rows = Math.max(1, Math.min(6, (int) Math.ceil(total / 9.0)));
        this.inventory = Bukkit.createInventory(this, rows * 9, herald.render("achievement.menu-title",
                Placeholder.unparsed("done", String.valueOf(done)),
                Placeholder.unparsed("total", String.valueOf(total))));
    }

    public static void open(AchievementService achievements, Herald herald, Player player) {
        if (!achievements.enabled()) {
            herald.send(player, "achievement.disabled");
            return;
        }
        new AchievementMenu(achievements, herald, player.getUniqueId()).open(player);
    }

    @Override
    public void render() {
        inventory.clear();
        List<PluginConfig.AchievementDefinition> all = achievements.all();
        for (int i = 0; i < Math.min(all.size(), inventory.getSize()); i++) {
            PluginConfig.AchievementDefinition def = all.get(i);
            AchievementService.Progress p = achievements.progress(viewer, def.id());
            int filled = (int) Math.floor(BAR_LENGTH * Math.min(1.0, p.value() / (double) Math.max(1, def.goal())));
            Material mat = Material.matchMaterial(def.icon().toUpperCase(Locale.ROOT));
            if (mat == null || !mat.isItem()) {
                mat = Material.GOLD_INGOT;
            }
            List<Component> lore = new ArrayList<>();
            if (!def.description().isBlank()) {
                lore.add(herald.parse(def.description()));
            }
            lore.add(Component.empty());
            lore.add(herald.render("achievement.progress",
                    Placeholder.unparsed("value", String.valueOf(p.value())),
                    Placeholder.unparsed("goal", String.valueOf(def.goal())),
                    Placeholder.unparsed("bar", "|".repeat(filled)),
                    Placeholder.unparsed("rest", "|".repeat(BAR_LENGTH - filled))));
            lore.add(herald.render("achievement.reward",
                    Placeholder.unparsed("coins", String.valueOf(def.coins())),
                    Placeholder.unparsed("xp", String.valueOf(def.xp()))));
            lore.add(Component.empty());
            lore.add(herald.render(p.done() ? "achievement.done" : "achievement.open"));

            ItemStack icon = ItemStack.of(p.done() ? mat : Material.GRAY_DYE);
            icon.setData(DataComponentTypes.ITEM_NAME, ItemFactory.plain(herald.parse(def.name())));
            icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
            if (p.done()) {
                icon.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(i, icon);
        }
    }

    @Override
    public void click(Player player, int slot) {
        // informatief menu
    }
}
