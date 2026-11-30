package nl.kingdomserver.hungergames.command;

import org.bukkit.permissions.Permissible;

public final class Permissions {

    public static final String PLAY = "kingdomtoernooi.play";
    public static final String STAFF = "kingdomtoernooi.staff";
    public static final String ADMIN = "kingdomtoernooi.admin";
    public static final String BYPASS = "kingdomtoernooi.bypass";
    public static final String BUILDER = "kingdomtoernooi.builder";
    public static final String DEVELOPER = "os.developer";

    private Permissions() {
    }

    /** Controleert de gevraagde permissie; iedereen met {@code os.developer} mag alles in deze plugin. */
    public static boolean has(Permissible permissible, String permission) {
        return permissible != null
                && (permissible.hasPermission(permission) || permissible.hasPermission(DEVELOPER));
    }
}
