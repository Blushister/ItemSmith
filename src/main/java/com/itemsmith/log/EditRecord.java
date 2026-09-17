package com.itemsmith.log;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * One line of the journal: who changed what, when.
 *
 * <p>The item is kept as its registry id and its custom name rather than as a full stack.
 * A journal that stored every snapshot would grow without bound and would mostly duplicate
 * what the item itself already carries; what moderation needs is enough to recognise an item
 * and find who made it.</p>
 *
 * @param editId     unique id, also stamped into the item itself
 * @param author     staff member's name at the time of the edit
 * @param authorId   their uuid, which a rename cannot invalidate
 * @param timestamp  wall clock, in millis
 * @param itemId     registry id of the base item
 * @param itemName   custom name at the time, or empty
 * @param abilities  how many abilities the item carried after the edit
 * @param lineage    identifies the item across every edit it has ever had
 * @param kind       what happened: an edit, or a copy handed to somebody
 * @param subject    who received it, for a handout; empty for an edit
 */
public record EditRecord(String editId, String author, String authorId, long timestamp,
                         String itemId, String itemName, int abilities, String lineage,
                         Kind kind, String subject) {

    /**
     * The two things worth writing down.
     *
     * <p>One log rather than two. After an event the question is not "who changed this" but
     * "who got what" -- and the answer is only useful next to the history of the thing they
     * got. Splitting them would mean cross-referencing two screens to answer one question.</p>
     */
    public enum Kind { EDIT, HANDOUT }

    /** An edit, which is what most entries are. */
    public static EditRecord edit(String editId, String author, String authorId, long timestamp,
                                  String itemId, String itemName, int abilities, String lineage) {
        return new EditRecord(editId, author, authorId, timestamp, itemId, itemName,
                abilities, lineage, Kind.EDIT, "");
    }

    /**
     * Every text field is forced non-null.
     *
     * <p>A journal written by an older build has no {@code lineage} at all, and the entries
     * Gson reads back from it arrive with a null there. Grouping and packet encoding both
     * assume a string, so a single missing field in a file from last week would take the
     * whole screen down. Repairing it here means nothing downstream has to ask.</p>
     */
    public EditRecord {
        kind = kind == null ? Kind.EDIT : kind;
        subject = subject == null ? "" : subject;
        editId = editId == null ? "" : editId;
        author = author == null ? "" : author;
        authorId = authorId == null ? "" : authorId;
        itemId = itemId == null ? "" : itemId;
        itemName = itemName == null ? "" : itemName;
        lineage = lineage == null ? "" : lineage;
    }

    /**
     * Written by hand rather than composed.
     *
     * <p>{@code StreamCodec.composite} tops out at six components and this record has seven.
     * Dropping a field to fit would have meant losing the author's uuid, which is the only
     * part of an entry a rename cannot invalidate.</p>
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, EditRecord> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, record) -> {
                        buffer.writeUtf(record.editId());
                        buffer.writeUtf(record.author());
                        buffer.writeUtf(record.authorId());
                        buffer.writeVarLong(record.timestamp());
                        buffer.writeUtf(record.itemId());
                        buffer.writeUtf(record.itemName());
                        buffer.writeVarInt(record.abilities());
                        buffer.writeUtf(record.lineage());
                        buffer.writeVarInt(record.kind().ordinal());
                        buffer.writeUtf(record.subject());
                    },
                    buffer -> new EditRecord(
                            buffer.readUtf(),
                            buffer.readUtf(),
                            buffer.readUtf(),
                            buffer.readVarLong(),
                            buffer.readUtf(),
                            buffer.readUtf(),
                            buffer.readVarInt(),
                            buffer.readUtf(),
                            kindOf(buffer.readVarInt()),
                            buffer.readUtf()));

    /** Decoded defensively: an ordinal from a client is a number, not a promise. */
    private static Kind kindOf(int ordinal) {
        Kind[] values = Kind.values();
        return ordinal < 0 || ordinal >= values.length ? Kind.EDIT : values[ordinal];
    }

    /** Everything a search box should be able to match, lower-cased once. */
    public String haystack() {
        return (author + " " + itemId + " " + itemName + " " + editId + " " + lineage
                + " " + subject).toLowerCase(java.util.Locale.ROOT);
    }
}
