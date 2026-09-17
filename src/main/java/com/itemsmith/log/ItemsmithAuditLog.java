package com.itemsmith.log;

import com.itemsmith.config.ItemsmithConfig;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * Records what staff did with the editor.
 *
 * <p>Refusals are logged as well as successes: a burst of refused edits is how a
 * compromised staff account first shows up.</p>
 */
public final class ItemsmithAuditLog {

    private ItemsmithAuditLog() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    public static void applied(ServerPlayer author, ItemStack before, ItemStack after, UUID editId) {
        if (!enabled()) return;

        LOGGER.info("[Itemsmith][APPLIED] author={} ({}) edit={} item={} before={} after={}",
                author.getGameProfile().getName(),
                author.getUUID(),
                editId,
                after.getItem(),
                describe(before),
                describe(after));
    }

    public static void refused(ServerPlayer author, String reasonKey, String detail) {
        if (!enabled()) return;

        LOGGER.warn("[Itemsmith][REFUSED] author={} ({}) reason={} detail={}",
                author.getGameProfile().getName(),
                author.getUUID(),
                reasonKey,
                detail == null ? "-" : detail);
    }

    public static void deniedAccess(ServerPlayer player, String node) {
        if (!enabled()) return;

        LOGGER.warn("[Itemsmith][DENIED] player={} ({}) missing node={}",
                player.getGameProfile().getName(), player.getUUID(), node);
    }

    private static boolean enabled() {
        return ItemsmithConfig.INSTANCE.auditLogEnabled.get();
    }

    /** Compact one-line description -- the components map already renders readably. */
    private static String describe(ItemStack stack) {
        return stack.getCount() + "x " + stack.getItem() + " " + stack.getComponents();
    }
}
