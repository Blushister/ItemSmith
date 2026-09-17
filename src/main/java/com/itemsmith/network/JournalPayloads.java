package com.itemsmith.network;

import com.itemsmith.Itemsmith;
import com.itemsmith.log.EditJournal;
import com.itemsmith.log.EditRecord;
import com.itemsmith.log.JournalGroup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** The two messages the journal screen needs: ask for a page, receive one. */
public final class JournalPayloads {

    private JournalPayloads() {}

    /** How many groups one page carries; also the ceiling on a query's answer. */
    public static final int PAGE_SIZE = 40;

    /** How many edits of the selected group travel with the page. */
    public static final int DETAIL_SIZE = 64;

    /**
     * Grouping and scope travel packed into one number.
     *
     * <p>Two small enums in one varint rather than a wider packet: the low byte is how rows
     * are collapsed, the next is which entries count. Decoded without trusting either, since
     * both arrive from a client as plain integers.</p>
     */
    public static EditJournal.Grouping grouping(int packed) {
        EditJournal.Grouping[] values = EditJournal.Grouping.values();
        int ordinal = packed & 0xFF;
        return ordinal < 0 || ordinal >= values.length ? EditJournal.Grouping.ITEM : values[ordinal];
    }

    public static EditJournal.Scope scope(int packed) {
        EditJournal.Scope[] values = EditJournal.Scope.values();
        int ordinal = (packed >> 8) & 0xFF;
        return ordinal < 0 || ordinal >= values.length ? EditJournal.Scope.ALL : values[ordinal];
    }

    /** The inverse, for the screen. */
    public static int pack(int grouping, int scope) {
        return (grouping & 0xFF) | ((scope & 0xFF) << 8);
    }

    /**
     * Client to server: send me the groups matching this filter, and the history of this one.
     *
     * <p>The filtering and the grouping happen on the server rather than by shipping the whole
     * journal and collapsing it client-side: five thousand entries is a lot of packet for a
     * question whose answer is usually a dozen lines.</p>
     */
    public record Query(String filter, int grouping, String selected) implements CustomPacketPayload {

        public static final Type<Query> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "journal_query"));

        public static final StreamCodec<RegistryFriendlyByteBuf, Query> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8, Query::filter,
                        ByteBufCodecs.VAR_INT, Query::grouping,
                        ByteBufCodecs.STRING_UTF8, Query::selected,
                        Query::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server to client: here are the groups, newest first, plus the selected one's history.
     *
     * <p>The detail rides along with the list instead of costing a second round trip, because
     * the client asks for both together every time a row is clicked.</p>
     */
    public record Page(String filter, int grouping, int total, String selected,
                       List<JournalGroup> groups, List<EditRecord> detail)
            implements CustomPacketPayload {

        public static final Type<Page> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "journal_page"));

        public static final StreamCodec<RegistryFriendlyByteBuf, Page> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8, Page::filter,
                        ByteBufCodecs.VAR_INT, Page::grouping,
                        ByteBufCodecs.VAR_INT, Page::total,
                        ByteBufCodecs.STRING_UTF8, Page::selected,
                        JournalGroup.STREAM_CODEC.apply(ByteBufCodecs.list(PAGE_SIZE)), Page::groups,
                        EditRecord.STREAM_CODEC.apply(ByteBufCodecs.list(DETAIL_SIZE)), Page::detail,
                        Page::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
