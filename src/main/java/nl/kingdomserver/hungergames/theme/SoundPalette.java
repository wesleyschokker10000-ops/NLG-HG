package nl.kingdomserver.hungergames.theme;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import nl.kingdomserver.hungergames.config.ConfigIssues;
import nl.kingdomserver.hungergames.config.PluginConfig;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Hoorngeschal, trommels, kanonschoten en klokken van het Toernooi.
 */
public final class SoundPalette {

    public enum Cue {
        ANNOUNCE, COUNTDOWN, COUNTDOWN_FINAL, START_BELL, CANNON, REFILL, FEAST, BORDER, CROWN, KINGDOM_SELECT, JOIN, DENIED;

        String configKey() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    private volatile Map<Cue, Sound> sounds = new EnumMap<>(Cue.class);

    public void update(Map<String, PluginConfig.SoundDefinition> definitions, ConfigIssues issues) {
        Map<Cue, Sound> updated = new EnumMap<>(Cue.class);
        for (Cue cue : Cue.values()) {
            PluginConfig.SoundDefinition definition = definitions.get(cue.configKey());
            if (definition == null || definition.sound().isBlank()) {
                continue;
            }
            try {
                updated.put(cue, Sound.sound(Key.key(definition.sound().trim().toLowerCase(Locale.ROOT)),
                        Sound.Source.MASTER, definition.volume(), definition.pitch()));
            } catch (InvalidKeyException ex) {
                issues.warn("config.yml", "sounds." + cue.configKey(), "ongeldige sound-key '" + definition.sound() + "'.");
            }
        }
        this.sounds = updated;
    }

    public void play(Audience audience, Cue cue) {
        Sound sound = sounds.get(cue);
        if (sound != null) {
            audience.playSound(sound, Sound.Emitter.self());
        }
    }

    public void play(Iterable<? extends Audience> audiences, Cue cue) {
        Sound sound = sounds.get(cue);
        if (sound == null) {
            return;
        }
        for (Audience audience : audiences) {
            audience.playSound(sound, Sound.Emitter.self());
        }
    }
}
