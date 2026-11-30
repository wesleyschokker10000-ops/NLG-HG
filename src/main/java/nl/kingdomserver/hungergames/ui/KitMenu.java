package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.game.RoundExtras;
import nl.kingdomserver.hungergames.kit.KitRegistry;
import nl.kingdomserver.hungergames.loot.ItemFactory;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * "Kies je klasse": vrije en gekochte klassen kies je met een klik, andere koop je met Strijdpunten.
 */
public final class KitMenu extends MenuHolder {

    private final RoundExtras extras;
    private final Herald herald;
    private final PointsService points;
    private final UUID viewer;
    private final List<KitRegistry.Kit> kits;

    public KitMenu(RoundExtras extras, Herald herald, PointsService points, UUID viewer) {
        this.extras = extras;
        this.herald = herald;
        this.points = points;
        this.viewer = viewer;
        List<KitRegistry.Kit> all = extras.kits().all();
        this.kits = all.subList(0, Math.min(all.size(), 45));
        int rows = Math.max(1, Math.min(5, (int) Math.ceil(kits.size() / 9.0))) + 1;
        this.inventory = Bukkit.createInventory(this, rows * 9, herald.render("kit.menu-title"));
    }

    public RoundExtras extras() {
        return extras;
    }

    @Override
    public void render() {
        inventory.clear();
        Player player = Bukkit.getPlayer(viewer);
        String mine = extras.kitOf(viewer).map(KitRegistry.Kit::id).orElse(null);
        int balance = points.balance(viewer);
        for (int i = 0; i < kits.size(); i++) {
            KitRegistry.Kit kit = kits.get(i);
            boolean unlocked = player != null && extras.unlocked(player, kit);
            List<Component> lore = new ArrayList<>(kit.lore());
            lore.add(Component.empty());
            String status;
            if (kit.id().equals(mine)) {
                status = "kit.menu-selected";
            } else if (unlocked) {
                status = kit.free() ? "kit.menu-free" : "kit.menu-owned";
            } else {
                status = balance >= kit.price() ? "kit.menu-buy" : "kit.menu-too-expensive";
            }
            lore.add(herald.render(status, Placeholder.unparsed("price", String.valueOf(kit.price())),
                    Placeholder.unparsed("total", String.valueOf(balance))));
            if (kit.maxLevel() > 0) {
                int level = player == null ? 0 : extras.level(player, kit);
                lore.add(Component.empty());
                lore.add(herald.render("kit.menu-level", Placeholder.unparsed("level", String.valueOf(level)),
                        Placeholder.unparsed("max", String.valueOf(kit.maxLevel()))));
                if (level < kit.maxLevel()) {
                    KitRegistry.Upgrade next = kit.upgrades().get(level);
                    lore.add(herald.render("kit.menu-next"));
                    lore.addAll(next.lore());
                    if (unlocked) {
                        lore.add(herald.render(balance >= next.price() ? "kit.menu-upgrade" : "kit.menu-upgrade-too-expensive",
                                Placeholder.unparsed("price", String.valueOf(next.price())),
                                Placeholder.unparsed("total", String.valueOf(balance))));
                    }
                } else {
                    lore.add(herald.render("kit.menu-maxed"));
                }
            }
            ItemStack icon = ItemStack.of(kit.icon());
            icon.setData(DataComponentTypes.ITEM_NAME, kit.name());
            icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore.stream().map(ItemFactory::plain).toList()));
            if (kit.id().equals(mine)) {
                icon.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            inventory.setItem(i, icon);
        }
        ItemStack wallet = ItemStack.of(org.bukkit.Material.GOLD_NUGGET);
        wallet.setData(DataComponentTypes.ITEM_NAME, herald.render("kit.menu-points", Placeholder.unparsed("total", String.valueOf(balance))));
        inventory.setItem(inventory.getSize() - 5, wallet);
    }

    @Override
    public void click(Player player, int slot) {
        click(player, slot, org.bukkit.event.inventory.ClickType.LEFT);
    }

    /** Linksklik kiest of koopt de klasse, rechtsklik koopt het volgende upgrade-niveau. */
    @Override
    public void click(Player player, int slot, org.bukkit.event.inventory.ClickType type) {
        if (slot < 0 || slot >= kits.size()) {
            return;
        }
        KitRegistry.Kit kit = kits.get(slot);
        if (type.isRightClick() && extras.unlocked(player, kit) && kit.maxLevel() > 0) {
            extras.upgradeKit(player, kit);
        } else if (extras.unlocked(player, kit)) {
            extras.chooseKit(player, kit);
        } else {
            extras.buyKit(player, kit);
        }
    }
}
