package com.itemsmith.network;

import com.itemsmith.Itemsmith;
import com.itemsmith.library.LibraryEntry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Opening the shelf, listing it, and acting on one of its entries. */
public final class LibraryPayloads {

    private LibraryPayloads() {}

    /** Entries one page carries. */
    public static final int PAGE_SIZE = 60;

    /** Server to client: open the library screen. */
    public record Open() implements CustomPacketPayload {

        public static final Type<Open> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "library_open"));

        public static final StreamCodec<RegistryFriendlyByteBuf, Open> STREAM_CODEC =
                StreamCodec.unit(new Open());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: send me the shelf, filtered. */
    public record Query(String filter) implements CustomPacketPayload {

        public static final Type<Query> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "library_query"));

        public static final StreamCodec<RegistryFriendlyByteBuf, Query> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Query::filter, Query::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server to client: the shelf, newest first. */
    public record Page(String filter, int total, List<LibraryEntry> entries)
            implements CustomPacketPayload {

        public static final Type<Page> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "library_page"));

        public static final StreamCodec<RegistryFriendlyByteBuf, Page> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8, Page::filter,
                        ByteBufCodecs.VAR_INT, Page::total,
                        LibraryEntry.STREAM_CODEC.apply(ByteBufCodecs.list(PAGE_SIZE)), Page::entries,
                        Page::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Client to server: do something with an entry.
     *
     * <p>{@code argument} carries whatever the action needs -- a recipient's name, a new
     * label -- rather than giving each action its own packet for one string.</p>
     */
    public record Act(String id, Action action, String argument) implements CustomPacketPayload {

        /** SAVE takes the held item and puts it on the shelf; the rest act on an existing id. */
        public enum Action { SAVE, DELETE, GIVE, TAKE }

        public static final Type<Act> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "library_act"));

        public static final StreamCodec<RegistryFriendlyByteBuf, Act> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8, Act::id,
                        ByteBufCodecs.idMapper(index -> Action.values()[index], Action::ordinal),
                        Act::action,
                        ByteBufCodecs.STRING_UTF8, Act::argument,
                        Act::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
