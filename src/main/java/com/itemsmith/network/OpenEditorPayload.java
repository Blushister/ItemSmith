package com.itemsmith.network;

import com.itemsmith.Itemsmith;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

/**
 * Server to client: open the editor on this stack.
 *
 * <p>{@code grantedNodes} is a display hint so the screen can grey out what the player may
 * not touch. It is never trusted on the way back -- the server re-resolves permissions when
 * the edit is applied.</p>
 */
public record OpenEditorPayload(UUID sessionId, ItemStack stack, List<String> grantedNodes)
        implements CustomPacketPayload {

    public static final Type<OpenEditorPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "open_editor"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenEditorPayload> STREAM_CODEC =
            StreamCodec.composite(
                    UUIDUtil.STREAM_CODEC, OpenEditorPayload::sessionId,
                    ItemStack.OPTIONAL_STREAM_CODEC, OpenEditorPayload::stack,
                    ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), OpenEditorPayload::grantedNodes,
                    OpenEditorPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
