package com.itemsmith.log;

import com.itemsmith.Itemsmith;
import com.itemsmith.network.JournalPayloads;
import com.itemsmith.permission.PermissionNodes;
import com.itemsmith.permission.PermissionService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * Answers journal queries.
 *
 * <p>The permission is re-checked here, not only when the screen was opened: a client can
 * send this packet whenever it likes, and a staff member's rights may have been revoked while
 * their screen sat open.</p>
 */
public final class JournalHandler {

    private JournalHandler() {}

    public static void handleQuery(JournalPayloads.Query query, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;

        if (!PermissionService.has(player, PermissionNodes.EDIT)) {
            ItemsmithAuditLog.deniedAccess(player, PermissionNodes.EDIT);
            return;
        }

        try {
            send(player, query.filter(), query.grouping(), query.selected());
        } catch (RuntimeException e) {
            // A journal is a record, not state. Whatever one bad entry does to a query, it
            // must not cost the player their connection.
            Itemsmith.LOGGER.error("[Itemsmith] Journal query failed.", e);
            player.sendSystemMessage(Component.translatable("itemsmith.journal.failed"));
        }
    }

    /** Sends the grouped page matching a filter, plus the selected group's history. */
    public static void send(ServerPlayer player, String filter, int packed, String selected) {
        EditJournal.Grouping mode = JournalPayloads.grouping(packed);
        EditJournal.Scope scope = JournalPayloads.scope(packed);

        List<JournalGroup> groups =
                EditJournal.groups(filter, mode, scope, JournalPayloads.PAGE_SIZE);

        // The detail is only computed for a group that is actually in the page: a client asking
        // for the history of a key that was filtered out gets nothing rather than a scan.
        List<EditRecord> detail = groups.stream().anyMatch(g -> g.key().equals(selected))
                ? EditJournal.history(selected, mode, scope, JournalPayloads.DETAIL_SIZE)
                : List.of();

        Itemsmith.sendToPlayer(player, new JournalPayloads.Page(
                filter, JournalPayloads.pack(mode.ordinal(), scope.ordinal()),
                EditJournal.size(), detail.isEmpty() ? "" : selected, groups, detail));
    }

    /** Tells a player where the item in their hand came from, in chat. */
    public static void trace(ServerPlayer player) {
        EditRecord record = EditJournal.find(player.getMainHandItem());

        player.sendSystemMessage(record == null
                ? Component.translatable("itemsmith.journal.untracked")
                : Component.translatable("itemsmith.journal.traced",
                        record.author(), formatted(record.timestamp())));
    }

    static String formatted(long timestamp) {
        return java.time.Instant.ofEpochMilli(timestamp)
                .atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm"));
    }
}
