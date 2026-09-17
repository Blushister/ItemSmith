package com.itemsmith.network;

import com.itemsmith.Itemsmith;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: open the journal.
 *
 * <p>Carries nothing. The server has already checked the permission by the time it sends
 * this, and the first page follows immediately behind it.</p>
 */
public record OpenJournalPayload() implements CustomPacketPayload {

    public static final Type<OpenJournalPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "open_journal"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenJournalPayload> STREAM_CODEC =
            StreamCodec.unit(new OpenJournalPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
