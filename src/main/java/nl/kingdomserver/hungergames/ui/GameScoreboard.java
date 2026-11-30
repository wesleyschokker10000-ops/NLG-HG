package nl.kingdomserver.hungergames.ui;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Flikkervrij zijbord voor één strijder: vaste regels waarvan alleen de weergavenaam
 * wordt aangepast, met verborgen scoregetallen.
 * <p>
 * Elke strijder heeft een eigen scoreboard, zodat het globale scoreboard van de server
 * nooit wordt aangeraakt.
 */
public final class GameScoreboard {

    /** Gewenste teaminstelling voor naamkleuren. */
    public record TeamSpec(NamedTextColor color, Component prefix, Set<String> entries) {
    }

    private static final String TEAM_PREFIX = "kt_";
    private static final int MAX_LINES = 15;

    private final Scoreboard scoreboard;
    private final Objective objective;
    private final List<Component> shown = new ArrayList<>();
    private final Map<String, TeamSpec> appliedTeams = new HashMap<>();
    private Component title;

    public GameScoreboard(Component title) {
        this.scoreboard = Bukkit.getScoreboardManager().getNewScoreboard();
        this.objective = scoreboard.registerNewObjective("toernooi", Criteria.DUMMY, title);
        this.objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        this.objective.numberFormat(NumberFormat.blank());
        this.title = title;
    }

    public Scoreboard scoreboard() {
        return scoreboard;
    }

    public void title(Component newTitle) {
        if (!Objects.equals(title, newTitle)) {
            title = newTitle;
            objective.displayName(newTitle);
        }
    }

    public void lines(List<Component> lines) {
        int count = Math.min(lines.size(), MAX_LINES);
        for (int i = 0; i < count; i++) {
            Score score = objective.getScore(entry(i));
            int value = count - i;
            if (!score.isScoreSet() || score.getScore() != value) {
                score.setScore(value);
            }
            Component line = lines.get(i);
            if (i >= shown.size()) {
                shown.add(line);
                score.customName(line);
            } else if (!Objects.equals(shown.get(i), line)) {
                shown.set(i, line);
                score.customName(line);
            }
        }
        for (int i = shown.size() - 1; i >= count; i--) {
            scoreboard.resetScores(entry(i));
            shown.remove(i);
        }
    }

    private static String entry(int index) {
        return "kt_line_" + index;
    }

    /** Zorgt dat de teams (naamkleuren) precies overeenkomen met de opgegeven specificatie. */
    public void teams(Map<String, TeamSpec> specs) {
        for (Team team : Set.copyOf(scoreboard.getTeams())) {
            String id = team.getName().substring(Math.min(team.getName().length(), TEAM_PREFIX.length()));
            if (team.getName().startsWith(TEAM_PREFIX) && !specs.containsKey(id)) {
                team.unregister();
                appliedTeams.remove(id);
            }
        }
        for (Map.Entry<String, TeamSpec> spec : specs.entrySet()) {
            String name = TEAM_PREFIX + spec.getKey();
            Team team = scoreboard.getTeam(name);
            if (team == null) {
                team = scoreboard.registerNewTeam(name);
                team.setAllowFriendlyFire(true);
                team.setCanSeeFriendlyInvisibles(false);
                appliedTeams.remove(spec.getKey());
            }
            // Team#color() gooit een exceptie zolang er geen kleur is, dus we onthouden zelf wat er staat
            TeamSpec applied = appliedTeams.get(spec.getKey());
            if (applied == null || applied.color() != spec.getValue().color()) {
                team.color(spec.getValue().color());
            }
            if (applied == null || !Objects.equals(applied.prefix(), spec.getValue().prefix())) {
                team.prefix(spec.getValue().prefix());
            }
            appliedTeams.put(spec.getKey(), spec.getValue());
            Set<String> wanted = spec.getValue().entries();
            for (String existing : new HashSet<>(team.getEntries())) {
                if (!wanted.contains(existing)) {
                    team.removeEntry(existing);
                }
            }
            for (String entry : wanted) {
                if (!team.hasEntry(entry)) {
                    team.addEntry(entry);
                }
            }
        }
    }
}
