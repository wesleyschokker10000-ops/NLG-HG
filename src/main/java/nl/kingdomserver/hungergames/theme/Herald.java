package nl.kingdomserver.hungergames.theme;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import nl.kingdomserver.hungergames.config.MessagesConfig;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * De Koninklijke Heraut: zet berichten uit messages.yml om naar componenten
 * en verspreidt ze als chat, titel of actionbar.
 */
public final class Herald {

    public static final Title.Times SHORT_TITLE = Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(900), Duration.ofMillis(200));
    public static final Title.Times LONG_TITLE = Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(700));

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private final Logger logger;
    private final Set<String> warnedMissing = ConcurrentHashMap.newKeySet();

    private volatile MessagesConfig messages = MessagesConfig.of(java.util.Map.of(), java.util.Map.of());
    private volatile TagResolver theme = TagResolver.empty();
    private volatile Component prefix = Component.empty();
    private volatile TextColor primary = TextColor.color(0xD4A017);
    private volatile TextColor accent = TextColor.color(0x8B0000);
    private volatile TextColor parchment = TextColor.color(0xF1E3C6);

    public Herald(Logger logger) {
        this.logger = logger;
    }

    public void update(MessagesConfig messages, String serverIp) {
        this.messages = messages;
        this.primary = color(messages.string("theme.primary"), primary);
        this.accent = color(messages.string("theme.accent"), accent);
        this.parchment = color(messages.string("theme.parchment"), parchment);
        TagResolver colors = TagResolver.resolver(
                TagResolver.resolver("primary", Tag.styling(primary)),
                TagResolver.resolver("accent", Tag.styling(accent)),
                TagResolver.resolver("parchment", Tag.styling(parchment)),
                Placeholder.unparsed("ip", serverIp));
        String rawPrefix = messages.string("theme.prefix");
        this.prefix = rawPrefix == null ? Component.empty() : MINI.deserialize(rawPrefix, colors);
        this.theme = TagResolver.resolver(colors, Placeholder.component("prefix", prefix));
    }

    private TextColor color(String hex, TextColor fallback) {
        if (hex == null) {
            return fallback;
        }
        TextColor parsed = TextColor.fromHexString(hex.trim());
        if (parsed == null) {
            logger.warning("Ongeldige themakleur '" + hex + "' in messages.yml; standaardkleur wordt gebruikt.");
            return fallback;
        }
        return parsed;
    }

    public TextColor primary() {
        return primary;
    }

    public TextColor accent() {
        return accent;
    }

    public TextColor parchment() {
        return parchment;
    }

    public boolean has(String key) {
        return messages.has(key);
    }

    /** De ruwe MiniMessage-tekst, of null als de sleutel niet bestaat. */
    public String raw(String key) {
        return messages.string(key);
    }

    public Component parse(String miniMessage, TagResolver... resolvers) {
        return MINI.deserialize(miniMessage, TagResolver.resolver(theme, TagResolver.resolver(resolvers)));
    }

    public Component render(String key, TagResolver... resolvers) {
        String raw = messages.string(key);
        if (raw == null) {
            missing(key);
            return Component.text(key, NamedTextColor.RED);
        }
        return parse(raw, resolvers);
    }

    public List<Component> renderList(String key, TagResolver... resolvers) {
        List<String> raw = messages.list(key);
        if (raw == null) {
            missing(key);
            return List.of(Component.text(key, NamedTextColor.RED));
        }
        List<Component> lines = new ArrayList<>(raw.size());
        for (String line : raw) {
            lines.add(parse(line, resolvers));
        }
        return lines;
    }

    public List<String> rawList(String key) {
        List<String> raw = messages.list(key);
        if (raw == null) {
            missing(key);
            return List.of();
        }
        return raw;
    }

    private boolean silent(String key) {
        String raw = messages.string(key);
        return raw != null && raw.isEmpty();
    }

    /** Chatbericht met prefix. Lege berichten worden niet verstuurd. */
    public void send(Audience audience, String key, TagResolver... resolvers) {
        if (silent(key)) {
            return;
        }
        audience.sendMessage(prefix.append(render(key, resolvers)));
    }

    /** Chatbericht zonder prefix. */
    public void sendPlain(Audience audience, String key, TagResolver... resolvers) {
        if (silent(key)) {
            return;
        }
        audience.sendMessage(render(key, resolvers));
    }

    public void sendList(Audience audience, String key, TagResolver... resolvers) {
        for (Component line : renderList(key, resolvers)) {
            audience.sendMessage(line);
        }
    }

    public void broadcast(Iterable<? extends Audience> audiences, String key, TagResolver... resolvers) {
        if (silent(key)) {
            return;
        }
        Component message = prefix.append(render(key, resolvers));
        for (Audience audience : audiences) {
            audience.sendMessage(message);
        }
    }

    public void title(Audience audience, String titleKey, String subtitleKey, Title.Times times, TagResolver... resolvers) {
        Component title = titleKey == null ? Component.empty() : render(titleKey, resolvers);
        Component subtitle = subtitleKey == null ? Component.empty() : render(subtitleKey, resolvers);
        audience.showTitle(Title.title(title, subtitle, times));
    }

    public void titleAll(Iterable<? extends Audience> audiences, String titleKey, String subtitleKey, Title.Times times,
                         TagResolver... resolvers) {
        Component title = titleKey == null ? Component.empty() : render(titleKey, resolvers);
        Component subtitle = subtitleKey == null ? Component.empty() : render(subtitleKey, resolvers);
        Title shown = Title.title(title, subtitle, times);
        for (Audience audience : audiences) {
            audience.showTitle(shown);
        }
    }

    public void actionBar(Audience audience, String key, TagResolver... resolvers) {
        if (silent(key)) {
            return;
        }
        audience.sendActionBar(render(key, resolvers));
    }

    private void missing(String key) {
        if (warnedMissing.add(key)) {
            logger.warning("Bericht '" + key + "' ontbreekt in messages.yml.");
        }
    }
}
