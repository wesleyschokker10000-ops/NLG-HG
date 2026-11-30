package nl.kingdomserver.hungergames.game;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * De speelstijlen van een toernooi:
 * - NORMAAL: standaard Hunger Games
 * - KINGDOM: teams per kingdom met Iron Protection II-III uitrusting
 * - MANIA: sneller tempo, extra loot & geluksblokken, snelle gevechten met kill-boosts
 * - EMPIRE_VS_KINGDOM: Empire tegen één willekeurig kingdom in twee teams
 */
public enum GameStyle {
    NORMAAL("normaal"),
    KINGDOM("kingdom"),
    MANIA("mania"),
    EMPIRE_VS_KINGDOM("empire_vs_kingdom");

    private final String id;

    GameStyle(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String messageKey() {
        return "options.gamestyle." + id;
    }

    public static Optional<GameStyle> byId(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (GameStyle style : values()) {
            if (style.id.equals(normalized)) {
                return Optional.of(style);
            }
        }
        return Optional.empty();
    }

    public static GameStyle byIdOrDefault(String raw, GameStyle fallback) {
        return byId(raw).orElse(fallback);
    }

    public static List<String> ids() {
        return Arrays.stream(values()).map(GameStyle::id).toList();
    }
}
