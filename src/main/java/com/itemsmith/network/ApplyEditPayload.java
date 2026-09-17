package com.itemsmith.network;

import com.itemsmith.Itemsmith;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * Client to server: write this stack.
 *
 * <p>The only channel through which the editor can change anything. Everything arriving
 * here is suspect until {@code EditValidator} says otherwise.</p>
 */
public record ApplyEditPayload(UUID sessionId, ItemStack edited) implements CustomPacketPayload {

    public static final Type<ApplyEditPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "apply_edit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ApplyEditPayload> STREAM_CODEC =
            StreamCodec.composite(
                    UUIDUtil.STREAM_CODEC, ApplyEditPayload::sessionId,
                    ItemStack.OPTIONAL_STREAM_CODEC, ApplyEditPayload::edited,
                    ApplyEditPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
