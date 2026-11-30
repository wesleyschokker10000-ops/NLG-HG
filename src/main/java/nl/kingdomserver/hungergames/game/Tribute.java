package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.text.Component;
import nl.kingdomserver.hungergames.arena.ArenaPoint;
import nl.kingdomserver.hungergames.arena.BlockPos;
import nl.kingdomserver.hungergames.stats.StatsDelta;
import nl.kingdomserver.hungergames.ui.GameScoreboard;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Een strijder (tribuut van het Rijk) in één ronde.
 */
public final class Tribute {

    public enum Status {
        /** Bezittingen worden nog opgeslagen. */
        JOINING,
        /** In de Wachtzaal of nog overeind in de strijd. */
        ALIVE,
        /** Gevallen; nu Toeschouwer. */
        FALLEN
    }

    private final UUID uuid;
    private final String name;
    private final StatsDelta stats = new StatsDelta();
    private final Set<BlockPos> openedChests = new HashSet<>();
    private Status status = Status.JOINING;
    private int kills;
    private ArenaPoint anchor;
    private boolean crowned;
    private boolean pendingSpectator;
    private GameScoreboard scoreboard;
    private Scoreboard previousScoreboard;
    private Component previousHeader;
    private Component previousFooter;

    Tribute(Player player) {
        this.uuid = player.getUniqueId();
        this.name = player.getName();
    }

    public UUID uuid() {
        return uuid;
    }

    public String name() {
        return name;
    }

    public Player player() {
        return Bukkit.getPlayer(uuid);
    }

    public Status status() {
        return status;
    }

    void status(Status status) {
        this.status = status;
    }

    public boolean isAlive() {
        return status == Status.ALIVE;
    }

    public boolean isFallen() {
        return status == Status.FALLEN;
    }

    public int kills() {
        return kills;
    }

    void addKill() {
        kills++;
        stats.addKill();
    }

    public StatsDelta stats() {
        return stats;
    }

    /** @return true als deze kist voor het eerst door deze strijder geopend wordt */
    boolean openChest(BlockPos pos) {
        return openedChests.add(pos);
    }

    ArenaPoint anchor() {
        return anchor;
    }

    void anchor(ArenaPoint anchor) {
        this.anchor = anchor;
    }

    boolean crowned() {
        return crowned;
    }

    void crowned(boolean crowned) {
        this.crowned = crowned;
    }

    boolean pendingSpectator() {
        return pendingSpectator;
    }

    void pendingSpectator(boolean pendingSpectator) {
        this.pendingSpectator = pendingSpectator;
    }

    GameScoreboard scoreboard() {
        return scoreboard;
    }

    void scoreboard(GameScoreboard scoreboard) {
        this.scoreboard = scoreboard;
    }

    /** Onthoudt wat andere plugins de speler lieten zien, om het later terug te zetten. */
    void rememberDisplay(Player player) {
        this.previousScoreboard = player.getScoreboard();
        this.previousHeader = player.playerListHeader();
        this.previousFooter = player.playerListFooter();
    }

    Scoreboard previousScoreboard() {
        return previousScoreboard;
    }

    Component previousHeader() {
        return previousHeader;
    }

    Component previousFooter() {
        return previousFooter;
    }
}
