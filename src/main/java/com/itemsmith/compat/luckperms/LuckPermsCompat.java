package com.itemsmith.compat.luckperms;

import com.itemsmith.Itemsmith;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Reflective bridge to LuckPerms.
 *
 * <p>Everything here goes through reflection on purpose: Itemsmith must compile, load and
 * run on servers where LuckPerms is absent, so no LuckPerms type may ever appear in a
 * signature or a field. When LuckPerms is missing, {@link #checkPermission} returns
 * {@link Ternary#UNDEFINED} and the caller falls back to vanilla op levels.</p>
 */
public final class LuckPermsCompat {

    private LuckPermsCompat() {}

    /** Tri-state result: LuckPerms said yes, said no, or had nothing to say. */
    public enum Ternary { TRUE, FALSE, UNDEFINED }

    private static boolean initialised;
    private static boolean available;

    private static Object userManager;
    private static Method getUser;
    private static Method getCachedData;
    private static Method getPermissionData;
    private static Method checkPermissionMethod;
    private static Method asBoolean;
    private static Method result;

    /**
     * Resolves the LuckPerms API once, after the server has started.
     * Any failure downgrades the mod to op-level checks rather than breaking the server.
     */
    public static synchronized void init() {
        if (initialised) return;
        initialised = true;

        if (!ModList.get().isLoaded("luckperms")) {
            Itemsmith.LOGGER.info("[Itemsmith] LuckPerms not present -- falling back to op levels.");
            return;
        }

        try {
            Class<?> provider = Class.forName("net.luckperms.api.LuckPermsProvider");
            Object api = provider.getMethod("get").invoke(null);

            userManager = api.getClass().getMethod("getUserManager").invoke(api);
            getUser = userManager.getClass().getMethod("getUser", UUID.class);

            Class<?> userClass = Class.forName("net.luckperms.api.model.user.User");
            getCachedData = userClass.getMethod("getCachedData");

            Class<?> cachedDataClass = Class.forName("net.luckperms.api.cacheddata.CachedDataManager");
            getPermissionData = cachedDataClass.getMethod("getPermissionData");

            Class<?> permissionDataClass = Class.forName("net.luckperms.api.cacheddata.CachedPermissionData");
            checkPermissionMethod = permissionDataClass.getMethod("checkPermission", String.class);

            Class<?> tristateClass = Class.forName("net.luckperms.api.util.Tristate");
            asBoolean = tristateClass.getMethod("asBoolean");
            result = tristateClass.getMethod("name");

            available = true;
            Itemsmith.LOGGER.info("[Itemsmith] LuckPerms detected -- permission nodes are active.");
        } catch (ReflectiveOperationException | RuntimeException e) {
            available = false;
            Itemsmith.LOGGER.warn("[Itemsmith] LuckPerms present but its API could not be reached; "
                    + "falling back to op levels.", e);
        }
    }

    public static boolean isAvailable() {
        return available;
    }

    /**
     * Asks LuckPerms about a node.
     *
     * @return {@link Ternary#UNDEFINED} when LuckPerms is absent, the player is not loaded,
     *         or the node is simply not set -- the caller must then apply its own fallback.
     */
    public static Ternary checkPermission(UUID playerId, String node) {
        if (!available) return Ternary.UNDEFINED;

        try {
            Object user = getUser.invoke(userManager, playerId);
            if (user == null) return Ternary.UNDEFINED;

            Object cached = getCachedData.invoke(user);
            Object permissionData = getPermissionData.invoke(cached);
            Object tristate = checkPermissionMethod.invoke(permissionData, node);

            String name = (String) result.invoke(tristate);
            if ("UNDEFINED".equals(name)) return Ternary.UNDEFINED;
            return ((Boolean) asBoolean.invoke(tristate)) ? Ternary.TRUE : Ternary.FALSE;
        } catch (ReflectiveOperationException | RuntimeException e) {
            Itemsmith.LOGGER.debug("[Itemsmith] LuckPerms lookup failed for {}; treating as undefined.", node, e);
            return Ternary.UNDEFINED;
        }
    }
}
