package com.itemsmith.command;

import com.itemsmith.Itemsmith;
import com.itemsmith.editor.EditSession;
import com.itemsmith.log.ItemsmithAuditLog;
import com.itemsmith.log.JournalHandler;
import com.itemsmith.network.OpenEditorPayload;
import com.itemsmith.network.OpenJournalPayload;
import com.itemsmith.permission.PermissionNodes;
import com.itemsmith.permission.PermissionService;
import com.itemsmith.library.ItemLibrary;
import com.itemsmith.library.LibraryHandler;
import com.itemsmith.network.LibraryPayloads;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Set;

/** {@code /itemsmith edit} -- opens the editor on the item in the player's main hand. */
public final class ItemsmithCommand {

    private ItemsmithCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("itemsmith")
                .then(Commands.literal("edit").executes(context -> edit(context.getSource())))
                // Named for the screen it opens. The old name still answers, because
                // it is in people's hands and in whatever macros they have bound.
                .then(Commands.literal("journal").executes(context -> log(context.getSource())))
                .then(Commands.literal("log").executes(context -> log(context.getSource())))
                .then(Commands.literal("trace").executes(context -> trace(context.getSource())))
                .then(Commands.literal("apotheosis")
                        .executes(context -> apotheosis(context.getSource())))
                .then(Commands.literal("library")
                        .executes(context -> library(context.getSource())))
                .then(Commands.literal("give")
                        .then(Commands.argument("player", EntityArgument.players())
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests(LIBRARY_IDS)
                                        .executes(context -> give(
                                                context.getSource(),
                                                EntityArgument.getPlayers(context, "player"),
                                                StringArgumentType.getString(context, "id"))))));

        dispatcher.register(root);
    }

    /** Ids on the shelf, so nobody has to remember a six-character code. */
    private static final SuggestionProvider<CommandSourceStack> LIBRARY_IDS =
            (context, builder) -> {
                for (String id : ItemLibrary.ids()) builder.suggest(id);
                return builder.buildFuture();
            };

    /** Opens the library: the shelf of finished rewards. */
    private static int library(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("itemsmith.command.players_only"));
            return 0;
        }
        if (!PermissionService.has(player, PermissionNodes.LIBRARY)) {
            ItemsmithAuditLog.deniedAccess(player, PermissionNodes.LIBRARY);
            source.sendFailure(Component.translatable("itemsmith.command.no_permission"));
            return 0;
        }

        Itemsmith.sendToPlayer(player, new LibraryPayloads.Open());
        LibraryHandler.send(player, "");
        return 1;
    }

    /**
     * Hands one copy to each named player: {@code @a} rewards a whole event at once.
     *
     * <p>A command as well as a screen, because handing out thirty rewards is a job for a
     * command block or a macro, not for thirty clicks.</p>
     */
    private static int give(CommandSourceStack source,
                            java.util.Collection<ServerPlayer> recipients, String id) {
        ServerPlayer staff = source.getPlayer();
        if (staff == null) {
            source.sendFailure(Component.translatable("itemsmith.command.players_only"));
            return 0;
        }
        if (!PermissionService.has(staff, PermissionNodes.LIBRARY)) {
            ItemsmithAuditLog.deniedAccess(staff, PermissionNodes.LIBRARY);
            source.sendFailure(Component.translatable("itemsmith.command.no_permission"));
            return 0;
        }

        // Stops at the first refusal -- unknown id or edition run out -- so it is said once.
        int given = 0;
        for (ServerPlayer recipient : recipients) {
            if (!LibraryHandler.hand(staff, recipient, id)) break;
            given++;
        }
        return given;
    }

    /** Opens the journal: who edited what, and when. */
    private static int log(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("itemsmith.command.players_only"));
            return 0;
        }
        if (!PermissionService.has(player, PermissionNodes.EDIT)) {
            ItemsmithAuditLog.deniedAccess(player, PermissionNodes.EDIT);
            source.sendFailure(Component.translatable("itemsmith.command.no_permission"));
            return 0;
        }

        Itemsmith.sendToPlayer(player, new OpenJournalPayload());
        JournalHandler.send(player, "", 0, "");
        return 1;
    }

    /** Says in chat where the item in hand came from -- no screen, no interruption. */
    private static int trace(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("itemsmith.command.players_only"));
            return 0;
        }
        if (!PermissionService.has(player, PermissionNodes.EDIT)) {
            // The one command that reads an item's history was the one that left none of its
            // own when it turned somebody away.
            ItemsmithAuditLog.deniedAccess(player, PermissionNodes.EDIT);
            source.sendFailure(Component.translatable("itemsmith.command.no_permission"));
            return 0;
        }

        JournalHandler.trace(player);
        return 1;
    }

    /**
     * Says what Apotheosis makes of the item in hand.
     *
     * <p>Here because an item can carry a perfectly correct rarity, socket count and affix
     * list and still show nothing in game -- Apotheosis honours an affix only on an item of a
     * fitting category, and only when the item has a rarity at all. Without a way to ask, the
     * only way to find that out is to guess, apply, and hover.</p>
     */
    private static int apotheosis(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("itemsmith.command.players_only"));
            return 0;
        }
        if (!PermissionService.has(player, PermissionNodes.EDIT)) {
            ItemsmithAuditLog.deniedAccess(player, PermissionNodes.EDIT);
            source.sendFailure(Component.translatable("itemsmith.command.no_permission"));
            return 0;
        }

        for (String line : com.itemsmith.compat.apotheosis.ApotheosisReport.of(
                player.getMainHandItem())) {
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return 1;
    }

    private static int edit(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("itemsmith.command.players_only"));
            return 0;
        }

        if (!PermissionService.has(player, PermissionNodes.EDIT)) {
            ItemsmithAuditLog.deniedAccess(player, PermissionNodes.EDIT);
            source.sendFailure(Component.translatable("itemsmith.command.no_permission"));
            return 0;
        }

        ItemStack held = player.getItemBySlot(EquipmentSlot.MAINHAND);
        if (held.isEmpty()) {
            source.sendFailure(Component.translatable("itemsmith.command.empty_hand"));
            return 0;
        }

        int slot = player.getInventory().selected;
        Set<String> grantedNodes = PermissionService.grantedEditingNodes(player);
        EditSession session = Itemsmith.sessions().open(player, slot, held, grantedNodes);

        Itemsmith.sendToPlayer(player, new OpenEditorPayload(
                session.id(), session.original(), new ArrayList<>(grantedNodes)));

        return 1;
    }
}
