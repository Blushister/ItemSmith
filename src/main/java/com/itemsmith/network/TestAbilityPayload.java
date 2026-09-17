package com.itemsmith.network;

import com.itemsmith.Itemsmith;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * Client to server: fire this ability once, without saving anything.
 *
 * <p>Carries the whole edited stack rather than an ability id, so the preview runs against
 * exactly what the editor is showing -- including changes that have not been applied. It also
 * means the stack goes through the same validator as a real edit: a preview must not be a way
 * around the caps a save would enforce.</p>
 */
public record TestAbilityPayload(UUID sessionId, ItemStack edited, int index)
        implements CustomPacketPayload {

    public static final Type<TestAbilityPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "test_ability"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TestAbilityPayload> STREAM_CODEC =
            StreamCodec.composite(
                    UUIDUtil.STREAM_CODEC, TestAbilityPayload::sessionId,
                    ItemStack.OPTIONAL_STREAM_CODEC, TestAbilityPayload::edited,
                    ByteBufCodecs.VAR_INT, TestAbilityPayload::index,
                    TestAbilityPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
