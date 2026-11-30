package nl.kingdomserver.hungergames.game;

/**
 * Een eenvoudige aftelling in hele seconden.
 */
public final class Countdown {

    private int total;
    private int remaining;

    public void start(int seconds) {
        this.total = Math.max(0, seconds);
        this.remaining = this.total;
    }

    /** Kort de aftelling in zonder hem te verlengen. */
    public boolean shortenTo(int seconds) {
        if (remaining > seconds) {
            remaining = Math.max(0, seconds);
            total = Math.max(total, remaining);
            return true;
        }
        return false;
    }

    /** Telt een seconde af en geeft de resterende tijd terug. */
    public int tick() {
        if (remaining > 0) {
            remaining--;
        }
        return remaining;
    }

    public int remaining() {
        return remaining;
    }

    public boolean finished() {
        return remaining <= 0;
    }

    /** Voortgang van 1.0 (net begonnen) naar 0.0 (afgelopen). */
    public float progress() {
        return total <= 0 ? 0f : Math.max(0f, Math.min(1f, remaining / (float) total));
    }

    /** Momenten waarop de heraut de tijd omroept. */
    public static boolean isAnnouncement(int seconds) {
        return seconds == 120 || seconds == 60 || seconds == 30 || seconds == 20 || seconds == 10 || (seconds > 0 && seconds <= 5);
    }
}
