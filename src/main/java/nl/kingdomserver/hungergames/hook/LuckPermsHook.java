package nl.kingdomserver.hungergames.hook;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.util.logging.Logger;

/**
 * Optionele koppeling met LuckPerms (via reflectie zodat er geen harde compile-afhankelijkheid nodig is).
 * Leest de LuckPerms-prefix van een speler en zet legacy-kleurcodes (&amp;, &amp;#RRGGBB, §) of MiniMessage om naar Component.
 */
public final class LuckPermsHook {

    private static final LegacyComponentSerializer AMPERSAND = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();
    private static final LegacyComponentSerializer SECTION = LegacyComponentSerializer.builder()
            .character('§')
            .hexColors()
            .build();
    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private final Object api;
    private final Method getPlayerAdapter;
    private final Method getMetaData;
    private final Method getPrefix;

    private LuckPermsHook(Object api, Method getPlayerAdapter, Method getMetaData, Method getPrefix) {
        this.api = api;
        this.getPlayerAdapter = getPlayerAdapter;
        this.getMetaData = getMetaData;
        this.getPrefix = getPrefix;
    }

    public static LuckPermsHook create(Logger logger) {
        try {
            Class<?> lpClass = Class.forName("net.luckperms.api.LuckPerms");
            RegisteredServiceProvider<?> provider = Bukkit.getServicesManager().getRegistration(lpClass);
            if (provider == null || provider.getProvider() == null) {
                return null;
            }
            Object api = provider.getProvider();
            Method getPlayerAdapter = lpClass.getMethod("getPlayerAdapter", Class.class);
            Object adapter = getPlayerAdapter.invoke(api, Player.class);
            Method getMetaData = adapter.getClass().getMethod("getMetaData", Object.class);
            Class<?> metaClass = Class.forName("net.luckperms.api.cacheddata.CachedMetaData");
            Method getPrefix = metaClass.getMethod("getPrefix");
            logger.info("LuckPerms gevonden: LuckPerms-prefixen worden getoond in chat en tab.");
            return new LuckPermsHook(api, getPlayerAdapter, getMetaData, getPrefix);
        } catch (ClassNotFoundException ignored) {
            return null;
        } catch (ReflectiveOperationException ex) {
            logger.warning("LuckPerms is aanwezig maar kon niet worden gekoppeld: " + ex.getMessage());
            return null;
        }
    }

    /** Ruwe LuckPerms-prefix van deze speler, of lege string als er geen is. */
    public String rawPrefix(Player player) {
        if (api == null || player == null) {
            return "";
        }
        try {
            Object adapter = getPlayerAdapter.invoke(api, Player.class);
            Object meta = getMetaData.invoke(adapter, player);
            if (meta == null) {
                return "";
            }
            Object prefix = getPrefix.invoke(meta);
            return prefix == null ? "" : String.valueOf(prefix);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return "";
        }
    }

    public Component prefix(Player player) {
        return parsePrefix(rawPrefix(player));
    }

    /** Zet zowel legacy-kleuren (&amp; / § / &amp;#hex) als MiniMessage om naar een Adventure-component. */
    public static Component parsePrefix(String raw) {
        if (raw == null || raw.isEmpty()) {
            return Component.empty();
        }
        if (raw.indexOf('§') >= 0) {
            return SECTION.deserialize(raw);
        }
        if (raw.indexOf('&') >= 0) {
            return AMPERSAND.deserialize(raw);
        }
        if (raw.indexOf('<') >= 0 && raw.indexOf('>') > raw.indexOf('<')) {
            return MINI.deserialize(raw);
        }
        return Component.text(raw);
    }
}
