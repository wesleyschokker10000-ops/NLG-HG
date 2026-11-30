package nl.kingdomserver.hungergames.game;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.theme.TimeFormat;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Het Laatste Duel: aftellen op de duelplekken, vechten, en als het te lang duurt
 * sluiten de muren zich en verwondt de lucht iedereen, zodat het altijd eindigt.
 */
final class DeathmatchPhase extends GamePhase {

    private final Countdown countdown = new Countdown();
    private boolean byTime;
    private boolean fighting;
    private boolean overtime;
    private int fightLeft;

    DeathmatchPhase(Game game) {
        super(game);
    }

    @Override
    GameState state() {
        return GameState.DEATHMATCH;
    }

    void byTime(boolean byTime) {
        this.byTime = byTime;
    }

    boolean fighting() {
        return fighting;
    }

    @Override
    void enter() {
        fighting = false;
        overtime = false;
        countdown.start(game.settings().deathmatch().countdown());
        game.gatherForDeathmatch(byTime);
    }

    @Override
    void tick() {
        if (!fighting) {
            int left = countdown.remaining();
            if (left <= 0) {
                fighting = true;
                fightLeft = game.settings().deathmatch().maxDuration();
                game.releaseForDuel();
                return;
            }
            List<Player> online = game.onlinePlayers();
            game.herald().titleAll(online, "deathmatch.title", "deathmatch.subtitle", Herald.SHORT_TITLE,
                    Placeholder.unparsed("time", TimeFormat.spoken(left)));
            game.services().sounds().play(online, left <= 3 ? SoundPalette.Cue.COUNTDOWN_FINAL : SoundPalette.Cue.COUNTDOWN);
            countdown.tick();
            return;
        }
        game.checkVictory();
        if (game.state() != GameState.DEATHMATCH) {
            return;
        }
        if (!overtime) {
            fightLeft--;
            if (fightLeft <= 0) {
                overtime = true;
                game.beginOvertime();
            }
        } else {
            game.overtimeDamage();
        }
    }

    @Override
    void effectTick(int ticks) {
        if (!fighting) {
            game.pedestalEffects(ticks);
        }
    }

    @Override
    void exit() {
        game.unfreezeAll();
    }

    @Override
    int secondsLeft() {
        if (!fighting) {
            return countdown.remaining();
        }
        return overtime ? -1 : fightLeft;
    }

    @Override
    String eventKey() {
        return fighting ? "event.overtime" : "event.fight";
    }

    @Override
    float progress() {
        if (!fighting) {
            return countdown.progress();
        }
        int max = Math.max(1, game.settings().deathmatch().maxDuration());
        return overtime ? 0f : fightLeft / (float) max;
    }

    @Override
    BossBar.Color barColor() {
        return BossBar.Color.PURPLE;
    }
}
