package com.itemsmith.library;

import com.itemsmith.Itemsmith;
import com.itemsmith.config.ItemsmithConfig;
import com.itemsmith.editor.ItemStamp;
import com.itemsmith.log.EditJournal;
import com.itemsmith.log.ItemsmithAuditLog;
import com.itemsmith.network.LibraryPayloads;
import com.itemsmith.permission.PermissionNodes;
import com.itemsmith.permission.PermissionService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * Answers the library screen.
 *
 * <p>Every action here is checked against a live permission, not against what the screen
 * believed when it opened. Handing out items is the one thing in this mod that changes what
 * other people own, so it is also the one with its own node.</p>
 */
public final class LibraryHandler {

    private LibraryHandler() {}

    public static void handleQuery(LibraryPayloads.Query query, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        if (!allowed(player, PermissionNodes.LIBRARY)) return;

        send(player, query.filter());
    }

    /** Sends the shelf to one player. */
    public static void send(ServerPlayer player, String filter) {
        List<LibraryEntry> entries = ItemLibrary.search(filter, LibraryPayloads.PAGE_SIZE);

        Itemsmith.sendToPlayer(player,
                new LibraryPayloads.Page(filter, ItemLibrary.size(), entries));
    }

    public static void handleAct(LibraryPayloads.Act act, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        if (!allowed(player, PermissionNodes.LIBRARY)) return;

        try {
            switch (act.action()) {
                case SAVE -> save(player, act.argument());
                case DELETE -> delete(player, act.id());
                case TAKE -> take(player, act.id());
                case GIVE -> give(player, act.id(), act.argument());
            }
        } catch (RuntimeException e) {
            Itemsmith.LOGGER.error("[Itemsmith] Library action failed.", e);
            player.sendSystemMessage(Component.translatable("itemsmith.library.failed"));
        }

        send(player, "");
    }

    // -- actions -------------------------------------------------------------

    /**
     * Puts whatever is in hand on the shelf.
     *
     * <p>The argument is {@code name|occasion|limit}, packed into one field because the whole
     * form is three short strings and three payloads for three strings is three payloads too
     * many.</p>
     */
    private static void save(ServerPlayer player, String argument) {
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            player.sendSystemMessage(Component.translatable("itemsmith.library.nothing_held"));
            return;
        }

        String[] parts = (argument == null ? "" : argument).split("\\|", -1);
        String name = parts.length > 0 ? parts[0] : "";
        String occasion = parts.length > 1 ? parts[1] : "";
        int limit = 0;
        if (parts.length > 2) {
            try {
                limit = Math.max(0, Math.min(9999, Integer.parseInt(parts[2].trim())));
            } catch (NumberFormatException ignored) {
                // A blank or unreadable limit means an open edition, which is the default.
            }
        }

        LibraryEntry entry = ItemLibrary.put(player, held, name, occasion, limit);
        player.sendSystemMessage(entry == null
                ? Component.translatable("itemsmith.library.full")
                : Component.translatable("itemsmith.library.saved", entry.name(), entry.id()));
    }

    private static void delete(ServerPlayer player, String id) {
        boolean removed = ItemLibrary.remove(id);

        player.sendSystemMessage(Component.translatable(removed
                ? "itemsmith.library.deleted" : "itemsmith.library.unknown", id));

        if (removed) {
            Itemsmith.LOGGER.info("[Itemsmith][LIBRARY] {} deleted entry {}.",
                    player.getGameProfile().getName(), id);
        }
    }

    /** A copy for the staff member's own hand, which still counts against the edition. */
    private static void take(ServerPlayer player, String id) {
        hand(player, player, id);
    }

    private static void give(ServerPlayer staff, String id, String recipientName) {
        ServerPlayer recipient = staff.server.getPlayerList().getPlayerByName(recipientName);

        if (recipient == null) {
            staff.sendSystemMessage(
                    Component.translatable("itemsmith.library.no_player", recipientName));
            return;
        }
        hand(staff, recipient, id);
    }

    /**
     * Mints one copy and puts it in someone's hands.
     *
     * <p>Written down before anything else can go wrong with it: a handout that reached a
     * player but not the log is exactly the case the log exists for.</p>
     */
    public static boolean hand(ServerPlayer staff, ServerPlayer recipient, String id) {
        LibraryEntry entry = ItemLibrary.get(id);
        if (entry == null) {
            staff.sendSystemMessage(Component.translatable("itemsmith.library.unknown", id));
            return false;
        }
        if (entry.exhausted()) {
            staff.sendSystemMessage(
                    Component.translatable("itemsmith.library.exhausted", entry.limit()));
            return false;
        }

        ItemStack copy = ItemLibrary.mint(staff.server, entry.id());
        if (copy.isEmpty()) {
            staff.sendSystemMessage(Component.translatable("itemsmith.library.failed"));
            return false;
        }

        int edition = editionOf(copy);
        EditJournal.handout(staff, recipient, copy, entry.id(), edition);

        if (!recipient.getInventory().add(copy)) recipient.drop(copy, false);

        staff.sendSystemMessage(Component.translatable("itemsmith.library.given",
                entry.name(), recipient.getGameProfile().getName(), edition));

        if (recipient != staff) {
            recipient.sendSystemMessage(
                    Component.translatable("itemsmith.library.received", entry.name()));
        }

        Itemsmith.LOGGER.info("[Itemsmith][GIVE] {} gave {} #{} to {}.",
                staff.getGameProfile().getName(), entry.id(), edition,
                recipient.getGameProfile().getName());
        return true;
    }

    private static int editionOf(ItemStack stack) {
        CompoundTag stamp = ItemStamp.read(stack);
        return stamp == null ? 0 : stamp.getInt(ItemStamp.KEY_EDITION);
    }

    private static boolean allowed(ServerPlayer player, String node) {
        if (!ItemsmithConfig.INSTANCE.libraryEnabled.get()) {
            player.sendSystemMessage(Component.translatable("itemsmith.library.disabled"));
            return false;
        }
        if (!PermissionService.has(player, node)) {
            ItemsmithAuditLog.deniedAccess(player, node);
            return false;
        }
        return true;
    }
}
