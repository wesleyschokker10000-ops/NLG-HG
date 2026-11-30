package nl.kingdomserver.hungergames.player;

import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;

/**
 * Bevriest een strijder op zijn pedestal: lopen en springen kan niet, rondkijken wel.
 * De modifiers zijn tijdelijk (transient) en worden dus nooit op schijf bewaard.
 */
public final class FreezeEffect {

    private static final NamespacedKey KEY = new NamespacedKey("kingdomtoernooi", "freeze");

    private FreezeEffect() {
    }

    public static void apply(Player player) {
        add(player, Attribute.MOVEMENT_SPEED);
        add(player, Attribute.JUMP_STRENGTH);
        player.setSprinting(false);
    }

    public static void clear(Player player) {
        remove(player, Attribute.MOVEMENT_SPEED);
        remove(player, Attribute.JUMP_STRENGTH);
    }

    public static boolean isFrozen(Player player) {
        AttributeInstance instance = player.getAttribute(Attribute.MOVEMENT_SPEED);
        return instance != null && find(instance) != null;
    }

    private static AttributeModifier find(AttributeInstance instance) {
        for (AttributeModifier modifier : instance.getModifiers()) {
            if (KEY.equals(modifier.getKey())) {
                return modifier;
            }
        }
        return null;
    }

    private static void add(Player player, Attribute attribute) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null && find(instance) == null) {
            instance.addTransientModifier(new AttributeModifier(KEY, -1.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    private static void remove(Player player, Attribute attribute) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) {
            AttributeModifier modifier = find(instance);
            if (modifier != null) {
                instance.removeModifier(modifier);
            }
        }
    }
}
