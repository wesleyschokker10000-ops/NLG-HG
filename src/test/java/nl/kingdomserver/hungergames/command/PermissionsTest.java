package nl.kingdomserver.hungergames.command;

import org.bukkit.permissions.Permissible;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionsTest {

    private static Permissible withPermissions(String... perms) {
        Set<String> set = Set.of(perms);
        return (Permissible) Proxy.newProxyInstance(
                Permissible.class.getClassLoader(),
                new Class<?>[]{Permissible.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("hasPermission") && args != null && args.length == 1 && args[0] instanceof String p) {
                        return set.contains(p);
                    }
                    return false;
                });
    }

    @Test
    void developerPermissionGrantsEveryPluginPermission() {
        Permissible dev = withPermissions("os.developer");

        assertTrue(Permissions.has(dev, Permissions.ADMIN));
        assertTrue(Permissions.has(dev, Permissions.PLAY));
        assertTrue(Permissions.has(dev, Permissions.STAFF));
        assertTrue(Permissions.has(dev, Permissions.BYPASS));
        assertTrue(Permissions.has(dev, Permissions.BUILDER));
    }

    @Test
    void playerWithoutDeveloperOnlyHasExplicitPermissions() {
        Permissible player = withPermissions(Permissions.PLAY);

        assertTrue(Permissions.has(player, Permissions.PLAY));
        assertFalse(Permissions.has(player, Permissions.ADMIN));
        assertFalse(Permissions.has(player, Permissions.BUILDER));
        assertFalse(Permissions.has(null, Permissions.PLAY));
    }
}
