package com.itemsmith.editor;

import com.itemsmith.Itemsmith;
import com.itemsmith.config.ItemsmithConfig;
import com.itemsmith.log.EditJournal;
import com.itemsmith.log.ItemsmithAuditLog;
import com.itemsmith.network.ApplyEditPayload;
import com.itemsmith.network.EditResultPayload;
import com.itemsmith.permission.PermissionNodes;
import com.itemsmith.permission.PermissionService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side landing point for {@link ApplyEditPayload}.
 *
 * <p>Runs the full gauntlet in order -- session, world state, permissions, values -- and
 * writes the slot only once every check has passed.</p>
 */
public final class ApplyEditHandler {

    private ApplyEditHandler() {}

    /** Told to the staff member when Apply would have changed nothing. */
    private static final String KEY_NO_CHANGE = "itemsmith.result.no_change";

    public static void handle(ApplyEditPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;

        EditSessionManager sessions = Itemsmith.sessions();

        Optional<EditSession> maybeSession = sessions.find(player.getUUID(), payload.sessionId());
        if (maybeSession.isEmpty()) {
            refuse(player, EditValidator.KEY_SESSION_EXPIRED, null);
            return;
        }
        EditSession session = maybeSession.get();

        // Re-check the permission to be here at all: nodes can be revoked while a screen is open.
        if (!PermissionService.has(player, PermissionNodes.EDIT)) {
            ItemsmithAuditLog.deniedAccess(player, PermissionNodes.EDIT);
            refuse(player, EditValidator.KEY_NO_PERMISSION, PermissionNodes.EDIT);
            sessions.close(player.getUUID());
            return;
        }

        ItemStack liveStack = player.getInventory().getItem(session.slot());
        ValidationResult slotCheck = EditValidator.validateSlotUnchanged(liveStack, session);
        if (!slotCheck.ok()) {
            refuse(player, slotCheck.messageKey(), slotCheck.detail());
            sessions.close(player.getUUID());
            return;
        }

        // Resolved now, not read from the payload: the client's copy is only a display hint.
        Set<String> grantedNodes = PermissionService.grantedEditingNodes(player);

        EditValidator.Limits limits = new EditValidator.Limits(
                ItemsmithConfig.INSTANCE.maxAttributeAmount.get(),
                ItemsmithConfig.INSTANCE.maxEnchantmentLevel.get(),
                ItemsmithConfig.INSTANCE.maxDurability.get());

        ValidationResult result = EditValidator.validate(payload.edited(), session, grantedNodes, limits);
        if (result.ok()) {
            result = EditValidator.validateSaveable(payload.edited(), player.registryAccess());
        }
        if (!result.ok()) {
            refuse(player, result.messageKey(), result.detail());
            return;
        }

        ItemStack before = session.original();
        ItemStack after = payload.edited().copy();

        // Opening the editor and pressing Apply is not an edit. Recording it anyway fills the
        // journal with items nobody touched, which is exactly the noise the journal exists to
        // cut through. Compared before the stamp is written, since the stamp always differs.
        if (ItemStack.matches(before, after)) {
            // The session stays open. Nothing happened, so there is nothing to close over --
            // and closing it would turn a harmless second click on Apply into a dead editor
            // that can only answer "session expired".
            Itemsmith.sendToPlayer(player, EditResultPayload.failure(KEY_NO_CHANGE, ""));
            return;
        }

        UUID editId = ItemStamp.apply(after, player);

        player.getInventory().setItem(session.slot(), after);
        player.containerMenu.broadcastChanges();
        sessions.close(player.getUUID());

        ItemsmithAuditLog.applied(player, before, after, editId);
        EditJournal.record(player, after, editId);
        Itemsmith.sendToPlayer(player, EditResultPayload.applied());
    }

    private static void refuse(ServerPlayer player, String messageKey, String detail) {
        ItemsmithAuditLog.refused(player, messageKey, detail);
        Itemsmith.sendToPlayer(player, EditResultPayload.failure(messageKey, detail));
    }
}
