package nl.kingdomserver.hungergames.command;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.arena.Arena;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import org.bukkit.entity.Player;

/**
 * Inschrijven via command of toegangsbord, met de bijbehorende heraut-melding.
 */
public final class JoinFeedback {

    private final ArenaManager arenas;
    private final Herald herald;
    private final SoundPalette sounds;

    public JoinFeedback(ArenaManager arenas, Herald herald, SoundPalette sounds) {
        this.arenas = arenas;
        this.herald = herald;
        this.sounds = sounds;
    }

    public void join(Player player, Arena arena) {
        Game.JoinResult result = arenas.join(player, arena);
        String key = switch (result) {
            case PENDING -> null;
            case DISABLED -> "join.arena-disabled";
            case IN_PROGRESS -> "join.in-progress";
            case RESETTING -> "join.resetting";
            case FULL -> "join.arena-full";
            case ALREADY_PLAYING -> "join.already-in-game";
        };
        if (key != null) {
            herald.send(player, key, Placeholder.unparsed("arena", arena.name()));
            sounds.play(player, SoundPalette.Cue.DENIED);
        }
    }
}
