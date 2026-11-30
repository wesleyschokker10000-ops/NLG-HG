package nl.kingdomserver.hungergames.tournament;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.arena.Arena;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.command.JoinFeedback;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.game.GameState;
import nl.kingdomserver.hungergames.game.GameStyle;
import nl.kingdomserver.hungergames.game.Tribute;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.theme.TimeFormat;
import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.stream.Collectors;

/**
 * Automatische wekelijkse toernooien: kondigt vooraf aan, opent de inschrijving op het geplande moment,
 * vergrendelt de gamestyle, start automatisch en kroont de Weekkampioen met extra beloningen.
 */
public final class WeeklyTournamentService implements Runnable {

    private final Plugin plugin;
    private final Tasks tasks;
    private final ConfigService config;
    private final ArenaManager arenas;
    private final JoinFeedback joins;
    private final Herald herald;
    private final SoundPalette sounds;
    private final Clock clock;
    private final File stateFile;

    private String lastTriggeredWeek = "";
    private String lastWinner = "";
    private final Set<String> announcedMarks = new HashSet<>();

    private Arena activeArena;
    private Game activeGame;
    private GameStyle activeStyle;
    private int registrationRemaining;
    private boolean registrationOpen;
    private boolean matchRunning;

    public WeeklyTournamentService(Plugin plugin, Tasks tasks, ConfigService config, ArenaManager arenas,
                                   JoinFeedback joins, Herald herald, SoundPalette sounds) {
        this(plugin, tasks, config, arenas, joins, herald, sounds, Clock.systemDefaultZone());
    }

    public WeeklyTournamentService(Plugin plugin, Tasks tasks, ConfigService config, ArenaManager arenas,
                                   JoinFeedback joins, Herald herald, SoundPalette sounds, Clock clock) {
        this.plugin = plugin;
        this.tasks = tasks;
        this.config = config;
        this.arenas = arenas;
        this.joins = joins;
        this.herald = herald;
        this.sounds = sounds;
        this.clock = clock;
        this.stateFile = new File(plugin.getDataFolder(), "weekly-tournament.yml");
    }

    public void load() {
        if (!stateFile.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(stateFile.toPath(), StandardCharsets.UTF_8));
            lastTriggeredWeek = yaml.getString("last-triggered-week", "");
            lastWinner = yaml.getString("last-winner", "");
        } catch (IOException | InvalidConfigurationException ex) {
            plugin.getLogger().log(Level.WARNING, "Kon weekly-tournament.yml niet lezen", ex);
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("last-triggered-week", lastTriggeredWeek);
        yaml.set("last-winner", lastWinner);
        String content = yaml.saveToString();
        CompletableFuture.runAsync(() -> {
            try {
                Files.writeString(stateFile.toPath(), content, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                plugin.getLogger().log(Level.WARNING, "Kon weekly-tournament.yml niet opslaan", ex);
            }
        }, tasks.async());
    }

    public boolean isRegistrationOpen() {
        return registrationOpen;
    }

    public boolean isActive() {
        return registrationOpen || matchRunning;
    }

    /** Korte status voor het Lobby Scoreboard en PlaceholderAPI. */
    public Component statusComponent() {
        PluginConfig.WeeklyTournament cfg = config.config().weeklyTournament();
        if (!cfg.enabled()) {
            return herald.render("weekly.status-off");
        }
        if (registrationOpen) {
            return herald.render("weekly.status-open");
        }
        if (matchRunning) {
            return herald.render("weekly.status-running");
        }
        ZonedDateTime now = ZonedDateTime.now(clock).withZoneSameInstant(cfg.timezone());
        ZonedDateTime next = TournamentSchedule.nextOccurrence(now, cfg.day(), cfg.time());
        return Component.text(TournamentSchedule.formatCountdown(Duration.between(now, next)));
    }

    public String statusPlain() {
        PluginConfig.WeeklyTournament cfg = config.config().weeklyTournament();
        if (!cfg.enabled()) {
            return "Uit";
        }
        if (registrationOpen) {
            return "OPEN";
        }
        if (matchRunning) {
            return "BEZIG";
        }
        ZonedDateTime now = ZonedDateTime.now(clock).withZoneSameInstant(cfg.timezone());
        ZonedDateTime next = TournamentSchedule.nextOccurrence(now, cfg.day(), cfg.time());
        return TournamentSchedule.formatCountdown(Duration.between(now, next));
    }

    /** Toont spelers info over het volgende wekelijkse toernooi. */
    public void showInfo(CommandSender sender) {
        PluginConfig.WeeklyTournament cfg = config.config().weeklyTournament();
        if (!cfg.enabled() && !isActive()) {
            herald.send(sender, "weekly.disabled");
            return;
        }
        ZonedDateTime now = ZonedDateTime.now(clock).withZoneSameInstant(cfg.timezone());
        ZonedDateTime next = TournamentSchedule.nextOccurrence(now, cfg.day(), cfg.time());
        GameStyle style = GameStyle.byIdOrDefault(cfg.gamestyle(), GameStyle.EMPIRE_VS_KINGDOM);
        String winnerText = lastWinner == null || lastWinner.isBlank()
                ? herald.raw("weekly.no-winner-yet")
                : lastWinner;
        herald.sendList(sender, "weekly.info",
                Placeholder.unparsed("when", TournamentSchedule.formatWhen(cfg.day(), cfg.time(), cfg.timezone())),
                Placeholder.unparsed("countdown", TournamentSchedule.formatCountdown(Duration.between(now, next))),
                Placeholder.component("style", herald.render(style.messageKey())),
                Placeholder.unparsed("coins", String.valueOf(cfg.winReward().coins())),
                Placeholder.unparsed("points", String.valueOf(cfg.winReward().points())),
                Placeholder.unparsed("last_winner", winnerText == null ? "-" : winnerText));
        if (registrationOpen) {
            herald.send(sender, "weekly.info-open");
        }
    }

    /** Laat een speler meedoen met de openstaande inschrijving van het weektoernooi. */
    public void join(Player player) {
        if (!registrationOpen || activeArena == null) {
            herald.send(player, "weekly.not-open");
            return;
        }
        joins.join(player, activeArena);
    }

    /** Start het wekelijkse toernooi direct (voor admins of vanuit de timer). */
    public boolean startNow(CommandSender initiator, GameStyle styleOverride) {
        if (isActive()) {
            if (initiator != null) {
                herald.send(initiator, "weekly.already-open");
            }
            return false;
        }
        PluginConfig.WeeklyTournament cfg = config.config().weeklyTournament();
        Optional<Arena> chosen = pickArena(cfg.arena());
        if (chosen.isEmpty()) {
            if (initiator != null) {
                herald.send(initiator, "weekly.no-arena");
            } else {
                plugin.getLogger().warning("Wekelijks toernooi kon niet starten: geen beschikbare geopende arena.");
            }
            return false;
        }
        Arena arena = chosen.get();
        Optional<Game> maybeGame = arenas.game(arena);
        if (maybeGame.isEmpty()) {
            if (initiator != null) {
                herald.send(initiator, "weekly.no-arena");
            }
            return false;
        }
        Game game = maybeGame.get();
        GameStyle style = styleOverride != null ? styleOverride
                : GameStyle.byIdOrDefault(cfg.gamestyle(), GameStyle.EMPIRE_VS_KINGDOM);

        activeArena = arena;
        activeGame = game;
        activeStyle = style;
        registrationOpen = true;
        matchRunning = false;
        registrationRemaining = cfg.registrationSeconds();
        game.markWeeklyTournament(style, this::onMatchFinished);

        announceRegistrationOpen(style, registrationRemaining);
        if (initiator != null) {
            herald.send(initiator, "weekly.started-admin",
                    Placeholder.unparsed("arena", arena.name()),
                    Placeholder.component("style", herald.render(style.messageKey())));
        }
        return true;
    }

    public void cancel(CommandSender initiator) {
        if (!isActive()) {
            herald.send(initiator, "weekly.not-open");
            return;
        }
        if (activeGame != null) {
            if (activeGame.state().isInGame()) {
                activeGame.stop();
            } else {
                activeGame.clearWeeklyTournament();
            }
        }
        resetState();
        herald.broadcast(Bukkit.getOnlinePlayers(), "weekly.cancelled-admin");
    }

    @Override
    public void run() {
        PluginConfig.WeeklyTournament cfg = config.config().weeklyTournament();
        if (registrationOpen) {
            tickRegistration(cfg);
            return;
        }
        if (matchRunning) {
            if (activeGame == null || activeGame.state() == GameState.WAITING || activeGame.state() == GameState.RESETTING) {
                resetState();
            }
            return;
        }
        if (!cfg.enabled()) {
            return;
        }
        ZonedDateTime now = ZonedDateTime.now(clock).withZoneSameInstant(cfg.timezone());
        ZonedDateTime scheduled = TournamentSchedule.thisWeekOccurrence(now, cfg.day(), cfg.time());
        String week = TournamentSchedule.weekKey(scheduled);
        if (week.equals(lastTriggeredWeek)) {
            return;
        }
        long secondsUntil = Duration.between(now, scheduled).getSeconds();
        // Aankondigingen vooraf (bijv. 60, 30, 15, 5, 1 minuut vooraf)
        if (secondsUntil > 0) {
            for (int minutes : cfg.announceMinutes()) {
                long markSeconds = minutes * 60L;
                if (secondsUntil <= markSeconds && secondsUntil > markSeconds - 10) {
                    String markKey = week + ":" + minutes;
                    if (announcedMarks.add(markKey)) {
                        GameStyle style = GameStyle.byIdOrDefault(cfg.gamestyle(), GameStyle.EMPIRE_VS_KINGDOM);
                        herald.broadcast(Bukkit.getOnlinePlayers(), "weekly.announce-soon",
                                Placeholder.unparsed("minutes", String.valueOf(minutes)),
                                Placeholder.component("style", herald.render(style.messageKey())));
                        sounds.play(Bukkit.getOnlinePlayers(), SoundPalette.Cue.ANNOUNCE);
                    }
                }
            }
            return;
        }
        // Geplande tijd bereikt (binnen een venster van 10 minuten zodat een korte restart niets mist)
        if (secondsUntil <= 0 && secondsUntil >= -600) {
            lastTriggeredWeek = week;
            save();
            startNow(null, null);
        }
    }

    private void tickRegistration(PluginConfig.WeeklyTournament cfg) {
        if (activeGame == null || activeArena == null) {
            resetState();
            return;
        }
        // Als het spel al is gestart (bijv. via forcestart of volle lobby)
        if (!activeGame.state().isLobby()) {
            registrationOpen = false;
            matchRunning = true;
            return;
        }
        registrationRemaining--;
        if (registrationRemaining == 60 || registrationRemaining == 30 || registrationRemaining == 10) {
            herald.broadcast(Bukkit.getOnlinePlayers(), "weekly.registration-tick",
                    Placeholder.unparsed("time", TimeFormat.spoken(registrationRemaining)));
            sounds.play(Bukkit.getOnlinePlayers(), SoundPalette.Cue.COUNTDOWN);
        }
        if (registrationRemaining <= 0) {
            int count = activeGame.participantCount();
            if (count < cfg.minPlayers()) {
                herald.broadcast(Bukkit.getOnlinePlayers(), "weekly.cancelled-players",
                        Placeholder.unparsed("count", String.valueOf(count)),
                        Placeholder.unparsed("min", String.valueOf(cfg.minPlayers())));
                activeGame.clearWeeklyTournament();
                resetState();
                return;
            }
            registrationOpen = false;
            matchRunning = true;
            activeGame.forceStart();
        }
    }

    private void announceRegistrationOpen(GameStyle style, int seconds) {
        Component button = herald.render("weekly.join-button")
                .clickEvent(ClickEvent.runCommand("/toernooi weektoernooi join"))
                .hoverEvent(HoverEvent.showText(herald.render("weekly.join-hover")));
        for (Player player : Bukkit.getOnlinePlayers()) {
            herald.send(player, "weekly.registration-open",
                    Placeholder.component("style", herald.render(style.messageKey())),
                    Placeholder.unparsed("time", TimeFormat.spoken(seconds)));
            player.sendMessage(button);
        }
        sounds.play(Bukkit.getOnlinePlayers(), SoundPalette.Cue.ANNOUNCE);
    }

    private void onMatchFinished(Game game, List<Tribute> winners) {
        if (game != activeGame) {
            return;
        }
        if (!winners.isEmpty()) {
            String names = winners.stream().map(Tribute::name).collect(Collectors.joining(", "));
            lastWinner = names;
            save();
            herald.broadcast(Bukkit.getOnlinePlayers(), "weekly.champion", Placeholder.unparsed("winner", names));
            sounds.play(Bukkit.getOnlinePlayers(), SoundPalette.Cue.CROWN);
        }
        resetState();
    }

    private Optional<Arena> pickArena(String preferred) {
        if (preferred != null && !preferred.isBlank()) {
            Optional<Arena> exact = arenas.arena(preferred)
                    .filter(Arena::enabled)
                    .filter(a -> arenas.game(a).map(g -> g.state() == GameState.WAITING).orElse(false));
            if (exact.isPresent()) {
                return exact;
            }
        }
        return arenas.arenas().stream()
                .filter(Arena::enabled)
                .filter(a -> arenas.game(a).map(g -> g.state() == GameState.WAITING && g.participantCount() == 0).orElse(false))
                .max(Comparator.comparingInt(Arena::maxPlayers));
    }

    private void resetState() {
        activeArena = null;
        activeGame = null;
        activeStyle = null;
        registrationOpen = false;
        matchRunning = false;
        registrationRemaining = 0;
    }
}
