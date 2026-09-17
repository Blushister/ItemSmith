package com.itemsmith.editor;

import net.minecraft.world.item.ItemStack;

import java.util.Set;
import java.util.UUID;

/**
 * One open editor screen.
 *
 * <p>The session pins the stack <em>and</em> the slot it came from. Without that pin, a
 * player could open the editor, drop the item into a chest, then apply -- and walk away
 * with a second copy. {@link EditValidator} compares the live slot against
 * {@link #original()} before anything is written.</p>
 *
 * @param id           identifies this session on the wire
 * @param slot         inventory slot index the item was taken from
 * @param original     exact copy of the stack as it was when the editor opened
 * @param grantedNodes editing nodes the player held at open time
 * @param openedAtMs   wall clock at open, used for expiry
 */
public record EditSession(
        UUID id,
        int slot,
        ItemStack original,
        Set<String> grantedNodes,
        long openedAtMs) {

    public boolean isExpired(long nowMs, int timeoutSeconds) {
        return nowMs - openedAtMs > timeoutSeconds * 1000L;
    }
}
