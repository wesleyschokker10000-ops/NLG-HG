package nl.kingdomserver.hungergames.stats;

/**
 * Wat een strijder in één toernooi heeft bijgedragen. Wordt bij het verlaten in één
 * keer bij de totalen in de database opgeteld.
 */
public final class StatsDelta {

    private int wins;
    private int kills;
    private int deaths;
    private int gamesPlayed;
    private int longestSurvival;
    private int chestsOpened;

    public void addWin() {
        wins++;
    }

    public void addKill() {
        kills++;
    }

    public void addDeath() {
        deaths++;
    }

    public void addGame() {
        gamesPlayed++;
    }

    public void survived(int seconds) {
        longestSurvival = Math.max(longestSurvival, seconds);
    }

    public void addChest() {
        chestsOpened++;
    }

    public boolean isEmpty() {
        return wins == 0 && kills == 0 && deaths == 0 && gamesPlayed == 0 && longestSurvival == 0 && chestsOpened == 0;
    }

    public int wins() {
        return wins;
    }

    public int kills() {
        return kills;
    }

    public int deaths() {
        return deaths;
    }

    public int gamesPlayed() {
        return gamesPlayed;
    }

    public int longestSurvival() {
        return longestSurvival;
    }

    public int chestsOpened() {
        return chestsOpened;
    }
}
