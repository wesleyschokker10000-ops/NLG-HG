package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.cosmetic.PrefixFormatter;
import nl.kingdomserver.hungergames.kingdom.Kingdom;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.TimeFormat;
import nl.kingdomserver.hungergames.ui.GameBossBar;
import nl.kingdomserver.hungergames.ui.GameScoreboard;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Scoreboard, bossbar, tab-lijst en naamkleuren van één toernooi. Alles wat hier
 * verandert, wordt bij het verlaten teruggezet.
 */
final class GameUi {

    private final Game game;
    private final GameBossBar bossBar = new GameBossBar();
    private boolean teamsDirty = true;

    GameUi(Game game) {
        this.game = game;
    }

    void reset() {
        teamsDirty = true;
    }

    void markTeamsDirty() {
        teamsDirty = true;
    }

    private PluginConfig.Ui settings() {
        return game.settings().ui();
    }

    void attach(Player player, Tribute tribute) {
        if (settings().scoreboard()) {
            GameScoreboard scoreboard = new GameScoreboard(game.herald().render("scoreboard.title"));
            tribute.scoreboard(scoreboard);
            player.setScoreboard(scoreboard.scoreboard());
        }
        if (settings().bossbar()) {
            bossBar.show(player);
        }
        teamsDirty = true;
    }

    void detach(Player player, Tribute tribute) {
        bossBar.hide(player);
        if (tribute.scoreboard() != null) {
            Scoreboard previous = tribute.previousScoreboard();
            player.setScoreboard(previous != null ? previous : Bukkit.getScoreboardManager().getMainScoreboard());
            tribute.scoreboard(null);
        }
        if (settings().tablist()) {
            player.sendPlayerListHeaderAndFooter(
                    tribute.previousHeader() != null ? tribute.previousHeader() : Component.empty(),
                    tribute.previousFooter() != null ? tribute.previousFooter() : Component.empty());
        }
        if (game.settings().tab().prefixesEnabled()) {
            player.playerListName(null);
        }
    }

    void update() {
        Herald herald = game.herald();
        GamePhase phase = game.phase();
        if (teamsDirty) {
            teamsDirty = false;
            syncTeams();
        }
        int seconds = phase.secondsLeft();
        int border = game.border().size();
        TagResolver common = TagResolver.resolver(
                Placeholder.unparsed("arena", game.arena().name()),
                Placeholder.component("phase", herald.render(game.state().messageKey())),
                Placeholder.component("gamestyle", herald.render(game.style().messageKey())),
                Placeholder.component("mode", herald.render(game.teamModeKey())),
                Placeholder.unparsed("players", String.valueOf(game.participantCount())),
                Placeholder.unparsed("max", String.valueOf(game.arena().maxPlayers())),
                Placeholder.unparsed("alive", String.valueOf(game.aliveCount())),
                Placeholder.unparsed("time", seconds >= 0 ? TimeFormat.clock(seconds) : "-"),
                Placeholder.component("event", herald.render(phase.eventKey())),
                Placeholder.unparsed("border", border >= 0 ? String.valueOf(border) : "-"));

        if (settings().bossbar()) {
            String key = "bossbar." + game.state().name().toLowerCase(Locale.ROOT);
            bossBar.update(herald.render(key, common), phase.progress(), phase.barColor());
        }

        List<String> layout = scoreboardLayout();
        Component title = settings().scoreboard() ? herald.render("scoreboard.title") : null;
        Component header = settings().tablist() ? herald.render("tab.header", common) : null;
        Component footer = settings().tablist() ? herald.render("tab.footer", common) : null;
        for (Tribute tribute : game.tributes()) {
            Player player = tribute.player();
            if (player == null || tribute.status() == Tribute.Status.JOINING) {
                continue;
            }
            GameScoreboard scoreboard = tribute.scoreboard();
            if (scoreboard != null) {
                TagResolver personal = TagResolver.resolver(common,
                        Placeholder.unparsed("kills", String.valueOf(tribute.kills())),
                        Placeholder.component("kingdom", game.kingdomName(tribute.uuid())));
                List<Component> lines = new ArrayList<>(layout.size());
                for (String line : layout) {
                    lines.add(herald.parse(line, personal));
                }
                scoreboard.title(title);
                scoreboard.lines(lines);
            }
            if (header != null) {
                player.sendPlayerListHeaderAndFooter(header, footer);
            }
        }
    }

    private List<String> scoreboardLayout() {
        List<String> raw = game.herald().rawList(game.state().isLobby() ? "scoreboard.waiting" : "scoreboard.game");
        if (game.kingdoms().enabled()) {
            return raw;
        }
        return raw.stream().filter(line -> !line.contains("<kingdom>")).toList();
    }

    /** Naamkleuren en tab-prefixen (LuckPerms, optionele prefix, kingdom) per strijder, en grijs voor gevallenen. */
    private void syncTeams() {
        PrefixFormatter prefixes = game.services().prefixes();
        boolean tabPrefixes = game.settings().tab().prefixesEnabled() && prefixes != null;
        boolean grayFallen = game.settings().spectator().tab() == PluginConfig.TabStyle.GRAY;
        Map<String, GameScoreboard.TeamSpec> specs = new HashMap<>();
        Set<String> fallen = new HashSet<>();

        for (Tribute tribute : game.tributes()) {
            Player player = tribute.player();
            if (tribute.isFallen() && grayFallen) {
                fallen.add(tribute.name());
                if (tabPrefixes && player != null) {
                    player.playerListName(prefixes.tabDisplayName(player, Optional.empty(), true));
                }
                continue;
            }
            Optional<Kingdom> kingdom = game.kingdomOf(tribute.uuid());
            NamedTextColor color = prefixes != null ? prefixes.nameColor(player) : NamedTextColor.GRAY;
            Component prefix = Component.empty();
            if (tabPrefixes && player != null) {
                prefix = prefixes.tabPrefix(player, kingdom);
                player.playerListName(prefixes.tabDisplayName(player, kingdom, false));
            }
            String teamId = "p_" + Integer.toHexString(tribute.uuid().hashCode());
            specs.put(teamId, new GameScoreboard.TeamSpec(color, prefix, Set.of(tribute.name())));
        }
        if (!fallen.isEmpty()) {
            specs.put("fallen", new GameScoreboard.TeamSpec(NamedTextColor.GRAY, Component.text("☠ ", NamedTextColor.DARK_GRAY), fallen));
        }
        for (Tribute tribute : game.tributes()) {
            if (tribute.scoreboard() != null) {
                tribute.scoreboard().teams(specs);
            }
        }
    }
}
