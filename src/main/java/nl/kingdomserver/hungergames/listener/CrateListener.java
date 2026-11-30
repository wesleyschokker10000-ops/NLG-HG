package nl.kingdomserver.hungergames.listener;

import nl.kingdomserver.hungergames.progression.CrateService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.ui.CrateMenu;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Opent de Mystery Crate roulette-GUI zodra een speler op de ingestelde kist in de lobby klikt.
 */
public final class CrateListener implements Listener {

    private final CrateService crates;
    private final Herald herald;

    public CrateListener(CrateService crates, Herald herald) {
        this.crates = crates;
        this.herald = herald;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || !crates.isCrateBlock(block)) {
            return;
        }
        event.setCancelled(true);
        CrateMenu.spin(crates, herald, event.getPlayer());
    }
}
