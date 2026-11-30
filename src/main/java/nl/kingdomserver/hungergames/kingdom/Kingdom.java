package nl.kingdomserver.hungergames.kingdom;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.inventory.meta.trim.TrimMaterial;

import java.util.List;

/**
 * Een rijk waarvoor strijders kunnen kiezen, inclusief eigen prefix, kleur, icoon en armor trim.
 */
public record Kingdom(String id, Component name, Component prefix, TextColor color, Material icon,
                      TrimMaterial trim, List<Component> lore) {

    public Color bukkitColor() {
        return Color.fromRGB(color.value());
    }

    /** De dichtstbijzijnde standaardkleur, voor naamkleuren boven het hoofd. */
    public NamedTextColor teamColor() {
        return NamedTextColor.nearestTo(color);
    }
}
