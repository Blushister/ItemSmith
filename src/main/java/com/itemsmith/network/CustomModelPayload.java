package com.itemsmith.network;

import com.itemsmith.Itemsmith;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: one server model. An empty name means "forget the ones you have".
 */
public record CustomModelPayload(String name, byte[] data) implements CustomPacketPayload {

    public static final Type<CustomModelPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "custom_model"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CustomModelPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(32), CustomModelPayload::name,
                    ByteBufCodecs.byteArray(1_000_000), CustomModelPayload::data,
                    CustomModelPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
