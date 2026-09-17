package com.itemsmith.network;

import com.itemsmith.Itemsmith;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: how the apply went.
 *
 * <p>{@code messageKey} is a translation key so the refusal reads in the player's own
 * language, and {@code detail} names the offending component or value when there is one.</p>
 */
public record EditResultPayload(boolean success, String messageKey, String detail)
        implements CustomPacketPayload {

    public static final Type<EditResultPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "edit_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EditResultPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, EditResultPayload::success,
                    ByteBufCodecs.STRING_UTF8, EditResultPayload::messageKey,
                    ByteBufCodecs.STRING_UTF8, EditResultPayload::detail,
                    EditResultPayload::new);

    public static EditResultPayload applied() {
        return new EditResultPayload(true, "itemsmith.apply.success", "");
    }

    public static EditResultPayload failure(String messageKey, String detail) {
        return new EditResultPayload(false, messageKey, detail == null ? "" : detail);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
