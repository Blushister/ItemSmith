package com.itemsmith.permission;

import com.itemsmith.compat.luckperms.LuckPermsCompat;
import com.itemsmith.config.ItemsmithConfig;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The single door through which every permission question passes.
 *
 * <p>Resolution order: LuckPerms first (when it has an opinion), vanilla op level otherwise.
 * Nothing else in the mod is allowed to ask about permissions directly -- that keeps the
 * fallback behaviour in one place.</p>
 */
public final class PermissionService {

    private PermissionService() {}

    private static final List<String> COMPONENT_NODES = List.of(
            PermissionNodes.APPEARANCE,
            PermissionNodes.STATS,
            PermissionNodes.COMPONENTS,
            PermissionNodes.ABILITIES,
            PermissionNodes.VISUALS,
            PermissionNodes.LIBRARY,
            PermissionNodes.APOTHEOSIS,
            PermissionNodes.NBT);

    public static boolean has(ServerPlayer player, String node) {
        LuckPermsCompat.Ternary verdict = LuckPermsCompat.checkPermission(player.getUUID(), node);
        return switch (verdict) {
            case TRUE -> true;
            case FALSE -> false;
            case UNDEFINED -> player.hasPermissions(ItemsmithConfig.INSTANCE.fallbackOpLevel.get());
        };
    }

    /**
     * Every editing node the player holds, minus {@link PermissionNodes#EDIT} itself.
     *
     * <p>This travels to the client so the screen can grey out what the player may not
     * touch. It is a display hint only -- the server re-checks the same nodes on apply,
     * because a client can always lie about what it was told.</p>
     */
    public static Set<String> grantedEditingNodes(ServerPlayer player) {
        Set<String> granted = new LinkedHashSet<>();
        for (String node : COMPONENT_NODES) {
            if (has(player, node)) granted.add(node);
        }
        return granted;
    }
}
