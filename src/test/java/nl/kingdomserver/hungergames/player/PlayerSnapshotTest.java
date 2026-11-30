package nl.kingdomserver.hungergames.player;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.exception.UnimplementedOperationException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PlayerSnapshotTest {

    /**
     * MockBukkit voor 1.21.4 implementeert een paar spelermethodes niet die de snapshot gebruikt;
     * deze testspeler vult die gaten in zonder het gedrag te veranderen.
     */
    private static final class TestPlayer extends PlayerMock {

        private float flySpeed = 0.1f;

        private TestPlayer(ServerMock server, String name) {
            super(server, name, UUID.randomUUID());
        }

        @Override
        public float getFlySpeed() {
            return flySpeed;
        }

        @Override
        public void setFlySpeed(float value) {
            flySpeed = value;
        }

        @Override
        public AttributeInstance getAttribute(Attribute attribute) {
            try {
                return super.getAttribute(attribute);
            } catch (UnimplementedOperationException ex) {
                return null;
            }
        }
    }

    private ServerMock server;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void restoresInventoryAndStatusAfterTheTournament() {
        TestPlayer player = new TestPlayer(server, "Henk");
        server.addPlayer(player);
        player.setGameMode(GameMode.CREATIVE);
        player.getInventory().setItem(0, new ItemStack(Material.DIAMOND_SWORD));
        player.getInventory().setItem(5, new ItemStack(Material.BREAD, 12));
        player.setLevel(17);
        player.setFoodLevel(9);
        player.setHealth(13.0);

        PlayerSnapshot snapshot = PlayerSnapshot.capture(player);

        player.getInventory().clear();
        player.getInventory().setItem(0, new ItemStack(Material.WOODEN_SWORD));
        player.setGameMode(GameMode.ADVENTURE);
        player.setLevel(0);
        player.setFoodLevel(20);
        player.setHealth(20.0);

        snapshot.apply(player);

        assertEquals(GameMode.CREATIVE, player.getGameMode());
        assertEquals(Material.DIAMOND_SWORD, player.getInventory().getItem(0).getType());
        assertEquals(12, player.getInventory().getItem(5).getAmount());
        assertEquals(17, player.getLevel());
        assertEquals(9, player.getFoodLevel());
        assertEquals(13.0, player.getHealth(), 0.001);
        assertNotNull(snapshot.location());
    }
}
