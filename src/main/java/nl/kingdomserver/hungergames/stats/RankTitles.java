package nl.kingdomserver.hungergames.stats;

import nl.kingdomserver.hungergames.config.PluginConfig;

import java.util.List;

/**
 * Rang-titels op basis van gewonnen kronen: Schildknaap, Ridder, Baron, Hertog, Kampioen.
 */
public final class RankTitles {

    private final List<PluginConfig.RankDefinition> ranks;

    /** @param ranks oplopend gesorteerd op benodigde wins */
    public RankTitles(List<PluginConfig.RankDefinition> ranks) {
        this.ranks = List.copyOf(ranks);
    }

    /** De MiniMessage-titel voor dit aantal wins, of een lege tekst als er geen rangen zijn. */
    public String titleFor(int wins) {
        String title = "";
        for (PluginConfig.RankDefinition rank : ranks) {
            if (wins >= rank.wins()) {
                title = rank.title();
            } else {
                break;
            }
        }
        return title;
    }
}
