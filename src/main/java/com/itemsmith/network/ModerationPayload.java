package com.itemsmith.network;

import com.itemsmith.Itemsmith;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: act on one journal entry.
 *
 * <p>Carries ids rather than a row index. An index would mean the server and the screen had
 * to agree on the ordering of a list that changes as staff work.</p>
 *
 * <p>Two ids, because the actions target two different things: locating and revoking act on
 * the whole lineage -- every version of an item that was ever handed out -- while taking a
 * copy needs one particular edit to reproduce.</p>
 */
public record ModerationPayload(String key, String snapshot, Action action)
        implements CustomPacketPayload {

    /** What the staff member asked for. */
    public enum Action { LOCATE, REVOKE, COPY, RESTORE }

    public static final Type<ModerationPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "moderation"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ModerationPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, ModerationPayload::key,
                    ByteBufCodecs.STRING_UTF8, ModerationPayload::snapshot,
                    ByteBufCodecs.idMapper(
                            index -> Action.values()[index], Action::ordinal),
                    ModerationPayload::action,
                    ModerationPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
