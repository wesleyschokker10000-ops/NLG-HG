package nl.kingdomserver.hungergames.game;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OptionCategoryTest {

    @Test
    void mostVotesWins() {
        assertEquals("nacht", OptionCategory.TIME.resolve(List.of("nacht", "dag", "nacht")));
    }

    @Test
    void tieGoesToTheFirstChoice() {
        assertEquals("dag", OptionCategory.TIME.resolve(List.of("nacht", "dag")));
        assertEquals("zonsondergang", OptionCategory.TIME.resolve(List.of("nacht", "zonsondergang")));
    }

    @Test
    void noVotesMeansDefault() {
        assertEquals("normaal", OptionCategory.HEALTH.resolve(List.of()));
        assertEquals("aan", OptionCategory.SPECIALS.resolve(List.of()));
        assertEquals("normaal", OptionCategory.GAMESTYLE.resolve(List.of()));
    }

    @Test
    void gameStyleVotesResolveCorrectly() {
        assertEquals("kingdom", OptionCategory.GAMESTYLE.resolve(List.of("mania", "kingdom", "kingdom")));
        assertEquals("empire_vs_kingdom", OptionCategory.GAMESTYLE.resolve(List.of("empire_vs_kingdom")));
        assertEquals(GameStyle.EMPIRE_VS_KINGDOM, GameStyle.byId("empire_vs_kingdom").orElseThrow());
        assertEquals(GameStyle.MANIA, GameStyle.byId("MANIA").orElseThrow());
    }

    @Test
    void teamModeVotesResolveSoloAndDuo() {
        assertEquals("solo", OptionCategory.TEAM_MODE.resolve(List.of()));
        assertEquals("duo", OptionCategory.TEAM_MODE.resolve(List.of("solo", "duo", "duo")));
        assertEquals("solo", OptionCategory.TEAM_MODE.resolve(List.of("duo", "solo")));
    }
}
