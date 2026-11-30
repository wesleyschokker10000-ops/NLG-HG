package nl.kingdomserver.hungergames.game;

import nl.kingdomserver.hungergames.config.PluginConfig;
import org.bukkit.Material;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Waarover strijders in de Wachtzaal stemmen. De eerste keuze is de standaard en wint bij gelijkspel.
 */
public enum OptionCategory {

    GAMESTYLE(List.of("normaal", "kingdom", "mania", "empire_vs_kingdom"),
            List.of(Material.IRON_SWORD, Material.IRON_CHESTPLATE, Material.TNT, Material.RED_BANNER)),
    TEAM_MODE(List.of("solo", "duo"), List.of(Material.PLAYER_HEAD, Material.GOLDEN_APPLE)),
    TIME(List.of("dag", "zonsondergang", "nacht"), List.of(Material.SUNFLOWER, Material.ORANGE_TULIP, Material.BLACK_CANDLE)),
    WEATHER(List.of("helder", "regen"), List.of(Material.LIGHT_BLUE_DYE, Material.WATER_BUCKET)),
    SPECIALS(List.of("aan", "uit"), List.of(Material.NETHER_STAR, Material.BARRIER)),
    HEALTH(List.of("normaal", "dubbel"), List.of(Material.APPLE, Material.GOLDEN_APPLE)),
    TEMPO(List.of("normaal", "snel"), List.of(Material.LEATHER_BOOTS, Material.SUGAR));

    private final List<String> choices;
    private final List<Material> icons;

    OptionCategory(List<String> choices, List<Material> icons) {
        this.choices = choices;
        this.icons = icons;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public List<String> choices() {
        return choices;
    }

    public String fallback() {
        return choices.get(0);
    }

    public Material icon(String choice) {
        int index = choices.indexOf(choice);
        return index < 0 ? Material.PAPER : icons.get(index);
    }

    public boolean enabledIn(PluginConfig.Options options, PluginConfig.Specials specials) {
        if (!options.enabled()) {
            return false;
        }
        return switch (this) {
            case GAMESTYLE -> options.gamestyle();
            case TEAM_MODE -> options.teamMode();
            case TIME -> options.time();
            case WEATHER -> options.weather();
            case SPECIALS -> options.specials() && specials.enabled();
            case HEALTH -> options.health();
            case TEMPO -> options.tempo();
        };
    }

    /** Meeste stemmen wint; bij gelijkspel de keuze die het eerst in de lijst staat. */
    public String resolve(Collection<String> votes) {
        String best = fallback();
        int bestCount = -1;
        for (String choice : choices) {
            int count = 0;
            for (String vote : votes) {
                if (vote.equals(choice)) {
                    count++;
                }
            }
            if (count > bestCount) {
                best = choice;
                bestCount = count;
            }
        }
        return best;
    }
}
