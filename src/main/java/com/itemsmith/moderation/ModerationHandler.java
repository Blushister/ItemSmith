package com.itemsmith.moderation;

import com.itemsmith.Itemsmith;
import com.itemsmith.log.EditJournal;
import com.itemsmith.log.ItemsmithAuditLog;
import com.itemsmith.network.ModerationPayload;
import com.itemsmith.permission.PermissionNodes;
import com.itemsmith.permission.PermissionService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Locate, revoke and hand back, driven from the journal screen.
 *
 * <p>Each of these walks every online inventory, so each is rate limited per player. A sweep
 * is cheap once and expensive in a loop, and a screen with a button is exactly the sort of
 * thing someone clicks repeatedly while waiting for an answer.</p>
 */
public final class ModerationHandler {

    private ModerationHandler() {}

    /** Minimum gap between two sweeps from the same staff member. */
    private static final long SWEEP_COOLDOWN_MS = 2000L;

    private static final Map<UUID, Long> LAST_SWEEP = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ModerationHandler::onPlayerJoin);
        ContactSweep.register();
    }

    public static void clear() {
        LAST_SWEEP.clear();
    }

    /**
     * Applies outstanding revocations as a player comes back.
     *
     * <p>On a server where nothing was ever revoked this is one empty-set check; the sweep
     * itself only ever runs for the handful of players who still hold a revoked item.</p>
     */
    private static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        int removed = RevocationRegistry.applyOnJoin(player);
        if (removed > 0) {
            player.sendSystemMessage(Component.translatable("itemsmith.moderation.revoked_yours"));
            Itemsmith.LOGGER.info("[Itemsmith] Removed {} revoked item(s) from {} on join.",
                    removed, player.getGameProfile().getName());
        }
    }

    // -- screen actions ------------------------------------------------------

    public static void handle(ModerationPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;

        if (!PermissionService.has(player, PermissionNodes.EDIT)) {
            ItemsmithAuditLog.deniedAccess(player, PermissionNodes.EDIT);
            return;
        }

        switch (payload.action()) {
            case LOCATE -> locate(player, payload.key());
            case REVOKE -> revoke(player, payload.key());
            case COPY -> copy(player, payload.snapshot());
            case RESTORE -> restore(player, payload.key());
        }
    }

    private static void locate(ServerPlayer staff, String key) {
        if (throttled(staff)) return;

        List<ItemTracker.Found> found = ItemTracker.locate(staff.server, key);
        if (found.isEmpty()) {
            staff.sendSystemMessage(Component.translatable("itemsmith.moderation.not_found"));
            // Precisely the case where the total is worth reading: nobody online has it, and
            // this says whether that is because it was destroyed or because it is hiding.
            sendTally(staff, key);
            return;
        }

        staff.sendSystemMessage(Component.translatable("itemsmith.moderation.found", found.size()));
        for (ItemTracker.Found entry : found) {
            // A negative slot means the ender chest, which is worth naming: "in Bob's
            // inventory" and "in Bob's ender chest" call for different follow-ups.
            staff.sendSystemMessage(Component.translatable(
                    entry.slot() < 0 ? "itemsmith.moderation.at_ender" : "itemsmith.moderation.at_slot",
                    entry.holder().getGameProfile().getName(),
                    entry.slot() < 0 ? -entry.slot() - 1 : entry.slot()));
        }
        sendTally(staff, key);
    }

    /**
     * The running total of what the enforcement has destroyed, when there is one.
     *
     * <p>Worded as "unaccounted for" rather than "still out there", because a copy that
     * burned in lava never passed through the ledger and would otherwise be reported as
     * surviving for ever.</p>
     */
    private static void sendTally(ServerPlayer staff, String key) {
        DestructionLedger.Tally tally = DestructionLedger.tally(key);
        if (tally == null) return;

        staff.sendSystemMessage(tally.editionSize() > 0
                ? Component.translatable("itemsmith.moderation.tally_limited",
                        tally.destroyed(), tally.editionSize(), tally.unaccounted())
                : Component.translatable("itemsmith.moderation.tally_open", tally.destroyed()));
    }

    private static void revoke(ServerPlayer staff, String key) {
        if (throttled(staff)) return;

        // Recorded first, so an item held by someone offline is still caught at their next
        // login. Sweeping alone would work for whoever happens to be connected and quietly
        // fail for everyone else.
        RevocationRegistry.revoke(key);
        int removed = ItemTracker.revoke(staff.server, key);

        // Two lines rather than one: the count is what happened now, the second line is
        // what is still going to happen. Reporting only the count reads as "done", and staff
        // would close the ticket on a copy that is sitting in a chest.
        staff.sendSystemMessage(Component.translatable("itemsmith.moderation.revoke_done", removed));
        staff.sendSystemMessage(Component.translatable("itemsmith.moderation.revoke_scope"));
        sendTally(staff, key);

        Itemsmith.LOGGER.warn("[Itemsmith][REVOKE] {} revoked edit {} ({} removed online, "
                        + "{} revocation(s) now enforced on contact).",
                staff.getGameProfile().getName(), key, removed, RevocationRegistry.size());
    }

    private static void restore(ServerPlayer staff, String key) {
        boolean lifted = RevocationRegistry.restore(key);
        staff.sendSystemMessage(Component.translatable(lifted
                ? "itemsmith.moderation.restore_done" : "itemsmith.moderation.restore_none"));
    }

    private static void copy(ServerPlayer staff, String editId) {
        ItemStack copy = EditJournal.snapshot(staff.server, editId);

        if (copy.isEmpty()) {
            staff.sendSystemMessage(Component.translatable("itemsmith.moderation.no_snapshot"));
            return;
        }

        if (!staff.getInventory().add(copy)) staff.drop(copy, false);

        staff.sendSystemMessage(Component.translatable("itemsmith.moderation.copy_done"));
        Itemsmith.LOGGER.info("[Itemsmith][COPY] {} took a copy of edit {}.",
                staff.getGameProfile().getName(), editId);
    }

    /** True when this player swept too recently; tells them why rather than doing nothing. */
    private static boolean throttled(ServerPlayer staff) {
        long now = System.currentTimeMillis();
        Long last = LAST_SWEEP.get(staff.getUUID());

        if (last != null && now - last < SWEEP_COOLDOWN_MS) {
            staff.sendSystemMessage(Component.translatable("itemsmith.moderation.too_fast"));
            return true;
        }

        LAST_SWEEP.put(staff.getUUID(), now);
        return false;
    }
}
