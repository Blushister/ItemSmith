package com.itemsmith.moderation;

import com.itemsmith.Itemsmith;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;

/**
 * Destroys a revoked item the moment somebody touches it.
 *
 * <p>A revocation sweep reaches the inventory and ender chest of players who are online, and
 * the login hook catches everyone else when they come back. Neither reaches a copy sitting in
 * a chest, and scanning every container in the world is not an option: it means loading every
 * chunk, which on an event server is minutes of freeze and the cost grows with the age of the
 * world. So the reach is extended the other way round -- rather than hunting the item down,
 * wait for it to come to a player, which it must before it can be used at all.</p>
 *
 * <p>Two moments count as contact. Opening any container walks the slots that were just put in
 * front of the player, so a copy in a chest, a barrel, a hopper or a shulker placed as a block
 * dies at the first opening. Picking an item up off the ground destroys it instead of handing
 * it over, which also covers a copy someone dropped to keep it out of a sweep.</p>
 *
 * <p>The cost follows the same rule as the rest of the moderation code: bounded, and only when
 * there is something to do. With nothing revoked, which is the normal state of a server, each
 * container opening costs one {@code isEmpty()} check and each pickup the same. With something
 * revoked it is one cheap component lookup per slot of the container actually opened, and
 * nothing else in the world is read.</p>
 *
 * <p>What this still does not reach: the contents of a shulker box that is itself sitting
 * inside a chest, because opening the chest shows the box and not what is in it. That copy
 * dies when the box is placed and opened.</p>
 */
public final class ContactSweep {

    private ContactSweep() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ContactSweep::onContainerOpen);
        NeoForge.EVENT_BUS.addListener(ContactSweep::onPickup);
    }

    /** Every slot the player was just shown, checked once. */
    private static void onContainerOpen(PlayerContainerEvent.Open event) {
        // The early exit is the point: a server that has never revoked anything pays exactly
        // this, on every chest in the world, forever.
        if (RevocationRegistry.isEmpty()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        AbstractContainerMenu menu = event.getContainer();
        int destroyed = 0;

        for (Slot slot : menu.slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;

            String key = RevocationRegistry.matchedKey(stack);
            if (key == null) continue;

            // Credited before the slot is cleared: the edition number lives on the stack.
            DestructionLedger.record(key, stack);
            slot.set(ItemStack.EMPTY);
            destroyed++;
        }

        if (destroyed == 0) return;

        // Without this the slot stays filled on the client until something else refreshes it,
        // and the player is looking at an item the server has already deleted.
        menu.broadcastChanges();

        player.sendSystemMessage(Component.translatable("itemsmith.moderation.revoked_on_contact"));
        Itemsmith.LOGGER.info("[Itemsmith][REVOKE] Destroyed {} revoked stack(s) in a container opened by {}.",
                destroyed, player.getGameProfile().getName());
    }

    /** A copy on the ground is destroyed rather than handed over. */
    private static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (RevocationRegistry.isEmpty()) return;
        if (event.getPlayer().level().isClientSide()) return;

        ItemStack stack = event.getItemEntity().getItem();
        String key = RevocationRegistry.matchedKey(stack);
        if (key == null) return;

        DestructionLedger.record(key, stack);
        event.setCanPickup(TriState.FALSE);
        event.getItemEntity().discard();

        if (event.getPlayer() instanceof ServerPlayer player) {
            player.sendSystemMessage(Component.translatable("itemsmith.moderation.revoked_on_contact"));
            Itemsmith.LOGGER.info("[Itemsmith][REVOKE] Destroyed a revoked stack {} tried to pick up.",
                    player.getGameProfile().getName());
        }
    }
}
