package nl.kingdomserver.hungergames.theme;

/**
 * Tijdnotatie voor de heraut: 1:05, 12:00, of 1u 02:03 voor lange tijden.
 */
public final class TimeFormat {

    private TimeFormat() {
    }

    public static String clock(int seconds) {
        int safe = Math.max(0, seconds);
        int hours = safe / 3600;
        int minutes = (safe % 3600) / 60;
        int secs = safe % 60;
        if (hours > 0) {
            return String.format("%du %02d:%02d", hours, minutes, secs);
        }
        return String.format("%d:%02d", minutes, secs);
    }

    /** Spreekt kleine aantallen seconden uit als "10 seconden", grotere als klok. */
    public static String spoken(int seconds) {
        int safe = Math.max(0, seconds);
        if (safe == 1) {
            return "1 seconde";
        }
        if (safe < 60) {
            return safe + " seconden";
        }
        if (safe % 60 == 0) {
            int minutes = safe / 60;
            return minutes == 1 ? "1 minuut" : minutes + " minuten";
        }
        return clock(safe);
    }
}
