package com.itemsmith.ability;

import com.itemsmith.Itemsmith;
import com.itemsmith.config.ItemsmithConfig;
import com.itemsmith.editor.EditSession;
import com.itemsmith.editor.EditValidator;
import com.itemsmith.editor.ValidationResult;
import com.itemsmith.log.ItemsmithAuditLog;
import com.itemsmith.network.TestAbilityPayload;
import com.itemsmith.permission.PermissionNodes;
import com.itemsmith.permission.PermissionService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Fires one ability for a staff member watching the editor.
 *
 * <p>The preview is a real effect in the real world -- that is the point of it -- so it goes
 * through every check a save does before it runs. Nothing is written to the item and nothing
 * is journalled: this is a rehearsal, not an edit.</p>
 */
public final class AbilityTestHandler {

    private AbilityTestHandler() {}

    /** Minimum gap between two previews from the same staff member. */
    private static final long COOLDOWN_MS = 1200L;

    private static final Map<UUID, Long> LAST = new HashMap<>();

    public static void clear() {
        LAST.clear();
    }

    public static void handle(TestAbilityPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;

        Optional<EditSession> maybeSession =
                Itemsmith.sessions().find(player.getUUID(), payload.sessionId());
        if (maybeSession.isEmpty()) return;

        if (!PermissionService.has(player, PermissionNodes.EDIT)
                || !PermissionService.has(player, PermissionNodes.ABILITIES)) {
            ItemsmithAuditLog.deniedAccess(player, PermissionNodes.ABILITIES);
            return;
        }

        if (throttled(player)) return;

        // The same gauntlet a save runs. A preview that skipped it would be a way to fire an
        // ability the validator would have refused to store.
        Set<String> granted = PermissionService.grantedEditingNodes(player);
        EditValidator.Limits limits = new EditValidator.Limits(
                ItemsmithConfig.INSTANCE.maxAttributeAmount.get(),
                ItemsmithConfig.INSTANCE.maxEnchantmentLevel.get(),
                ItemsmithConfig.INSTANCE.maxDurability.get());

        ValidationResult result =
                EditValidator.validate(payload.edited(), maybeSession.get(), granted, limits);
        if (!result.ok()) {
            player.sendSystemMessage(Component.translatable(result.messageKey()));
            return;
        }

        List<Ability> abilities = AbilityStorage.read(payload.edited());
        if (payload.index() < 0 || payload.index() >= abilities.size()) return;

        AbilityRunner.preview(player.serverLevel(), player, payload.edited(),
                abilities.get(payload.index()), AbilityRunner.Origin.none());

        player.sendSystemMessage(Component.translatable("itemsmith.result.tested"));
    }

    private static boolean throttled(ServerPlayer player) {
        long now = System.currentTimeMillis();
        Long last = LAST.get(player.getUUID());

        if (last != null && now - last < COOLDOWN_MS) return true;

        LAST.put(player.getUUID(), now);
        return false;
    }
}
