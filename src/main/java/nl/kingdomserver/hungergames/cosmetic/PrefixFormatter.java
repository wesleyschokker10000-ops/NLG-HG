package nl.kingdomserver.hungergames.cosmetic;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.command.Permissions;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.game.Game;
import nl.kingdomserver.hungergames.hook.LuckPermsHook;
import nl.kingdomserver.hungergames.kingdom.Kingdom;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.entity.Player;

import java.util.Optional;

/**
 * Bouwt chat- en tab-prefixen op uit LuckPerms, de optionele winkel-prefix, het gekozen kingdom
 * en de gekozen chatkleur. Thread-safe zodat {@code AsyncChatEvent} er veilig gebruik van kan maken.
 */
public final class PrefixFormatter {

    private final ConfigService config;
    private final Herald herald;
    private final CosmeticService cosmetics;
    private final ArenaManager arenas;
    private final LuckPermsHook luckPerms;

    public PrefixFormatter(ConfigService config, Herald herald, CosmeticService cosmetics,
                           ArenaManager arenas, LuckPermsHook luckPerms) {
        this.config = config;
        this.herald = herald;
        this.cosmetics = cosmetics;
        this.arenas = arenas;
        this.luckPerms = luckPerms;
    }

    /** Formatteert een volledige chatregel met LuckPerms-prefix, optionele winkel-prefix, kingdom-prefix en chatkleur. */
    public Component formatChat(Player player, Component originalMessage) {
        PluginConfig.Chat chat = config.config().chat();
        Component lpPrefix = chat.luckpermsPrefix() && luckPerms != null ? luckPerms.prefix(player) : Component.empty();
        Component customPrefix = chat.customPrefix() ? customPrefix(player) : Component.empty();
        Optional<Kingdom> kingdom = kingdomOf(player);
        Component kingdomPrefix = chat.kingdomPrefix() && kingdom.isPresent()
                ? herald.parse(chat.kingdomFormat(), Placeholder.component("kingdom", kingdom.get().prefix()))
                : Component.empty();

        Component name = Component.text(player.getName(), nameColor(player));
        Component message = applyChatColor(player, originalMessage);

        return herald.parse(chat.format(),
                Placeholder.component("lp_prefix", lpPrefix),
                Placeholder.component("custom_prefix", customPrefix),
                Placeholder.component("kingdom_prefix", kingdomPrefix),
                Placeholder.component("name", name),
                Placeholder.component("message", message));
    }

    /** Prefix voor tab-lijst en naamplaatje boven het hoofd (zonder spelernaam): kingdom staat eerst. */
    public Component tabPrefix(Player player, Optional<Kingdom> kingdomOverride) {
        PluginConfig.Tab tab = config.config().tab();
        if (!tab.prefixesEnabled()) {
            return Component.empty();
        }
        Component result = Component.empty();
        Optional<Kingdom> kingdom = kingdomOverride != null ? kingdomOverride : kingdomOf(player);
        if (tab.kingdomPrefix() && kingdom.isPresent()) {
            result = result.append(herald.parse(tab.kingdomFormat(), Placeholder.component("kingdom", kingdom.get().prefix())));
        }
        if (tab.luckpermsPrefix() && luckPerms != null) {
            Component lp = luckPerms.prefix(player);
            if (!Component.empty().equals(lp)) {
                result = result.append(lp);
            }
        }
        if (tab.customPrefix()) {
            Component custom = customPrefix(player);
            if (!Component.empty().equals(custom)) {
                result = result.append(custom);
            }
        }
        return result;
    }

    /** Naamkleur: staff wit, gewone spelers grijs. */
    public NamedTextColor nameColor(Player player) {
        if (player != null && (Permissions.has(player, Permissions.STAFF) || Permissions.has(player, Permissions.ADMIN))) {
            return NamedTextColor.WHITE;
        }
        return NamedTextColor.GRAY;
    }

    /** Volledige tab-weergavenaam (prefix + gekleurde naam). */
    public Component tabDisplayName(Player player, Optional<Kingdom> kingdomOverride, boolean fallen) {
        if (fallen) {
            return Component.text("☠ " + player.getName(), NamedTextColor.GRAY);
        }
        Optional<Kingdom> kingdom = kingdomOverride != null ? kingdomOverride : kingdomOf(player);
        Component prefix = tabPrefix(player, kingdom);
        return prefix.append(Component.text(player.getName(), nameColor(player)));
    }

    public Component customPrefix(Player player) {
        return cosmetics.equipped(player.getUniqueId(), CosmeticCategory.PREFIX)
                .map(item -> herald.parse(item.value()))
                .orElse(Component.empty());
    }

    public Component applyChatColor(Player player, Component originalMessage) {
        String plain = PlainTextComponentSerializer.plainText().serialize(originalMessage);
        Optional<CosmeticRegistry.Item> color = cosmetics.equipped(player.getUniqueId(), CosmeticCategory.CHAT_COLOR);
        String tag;
        if (color.isPresent() && !color.get().value().isEmpty()) {
            tag = color.get().value().trim();
        } else {
            tag = config.config().chat().defaultColor().trim();
        }
        if (tag.isEmpty()) {
            return originalMessage;
        }
        if ("<rainbow>".equalsIgnoreCase(tag)) {
            return herald.parse("<rainbow>" + escapeMiniMessage(plain) + "</rainbow>");
        }
        return herald.parse(tag + "<msg>", Placeholder.unparsed("msg", plain));
    }

    private Optional<Kingdom> kingdomOf(Player player) {
        Optional<Game> game = arenas.gameOf(player.getUniqueId());
        return game.flatMap(g -> g.kingdomOf(player.getUniqueId()));
    }

    private static String escapeMiniMessage(String input) {
        return input.replace("\\", "\\\\").replace("<", "\\<");
    }
}
