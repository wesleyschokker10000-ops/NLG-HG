package nl.kingdomserver.hungergames.stats;

import java.util.UUID;

/**
 * De totale statistieken van een strijder.
 */
public record PlayerStats(UUID uuid, String name, int wins, int kills, int deaths, int gamesPlayed,
                          int longestSurvival, int chestsOpened) {

    public static PlayerStats empty(UUID uuid, String name) {
        return new PlayerStats(uuid, name, 0, 0, 0, 0, 0, 0);
    }

    public PlayerStats plus(StatsDelta delta, String newName) {
        return new PlayerStats(uuid, newName, wins + delta.wins(), kills + delta.kills(), deaths + delta.deaths(),
                gamesPlayed + delta.gamesPlayed(), Math.max(longestSurvival, delta.longestSurvival()),
                chestsOpened + delta.chestsOpened());
    }

    /** Kills per keer gevallen, afgerond op twee decimalen. */
    public String killDeathRatio() {
        double ratio = deaths == 0 ? kills : (double) kills / deaths;
        return String.format(java.util.Locale.ROOT, "%.2f", ratio);
    }
}
