package nl.kingdomserver.hungergames.cosmetic;

import java.util.Locale;

/**
 * Categorieën in de Lobby Winkel (gekocht met Coins).
 */
public enum CosmeticCategory {
    CHAT_COLOR("chat_color"),
    PREFIX("prefix"),
    ARROW_TRAIL("arrow_trail"),
    KILL_EFFECT("kill_effect"),
    WIN_EFFECT("win_effect"),
    TRIM_PATTERN("trim_pattern"),
    KILL_SOUND("kill_sound"),
    KILL_MESSAGE("kill_message");

    private final String id;

    CosmeticCategory(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static CosmeticCategory byId(String raw) {
        if (raw == null) {
            return null;
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        for (CosmeticCategory category : values()) {
            if (category.id.equals(lower)) {
                return category;
            }
        }
        return null;
    }
}
