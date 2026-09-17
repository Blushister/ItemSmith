package com.itemsmith.log;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * One line of the journal's summary view: an item, not an edit.
 *
 * <p>A chronological list answers "what happened at 21:04", which is almost never the
 * question. Staff ask about <em>things</em> -- this sword, that batch of event rewards -- and
 * a sword edited five times is one thing, not five. Grouping is what makes the journal
 * readable once it holds more than a screenful.</p>
 *
 * @param key         lineage id, or the registry id when grouping by type
 * @param label       what to show: the custom name when there is one
 * @param itemId      registry id of the base item
 * @param edits       how many edits this group covers
 * @param lastAuthor  who touched it most recently
 * @param lastTime    when that was
 * @param latestEdit  edit id of the most recent pass, for copying
 * @param target      what locating and revoking should match on, or empty when the row is
 *                    not one thing you can act on
 * @param snapshot    whether that latest edit can still be reproduced
 * @param revoked     whether the group is currently revoked
 */
public record JournalGroup(String key, String label, String itemId, int edits,
                           String lastAuthor, long lastTime, String latestEdit,
                           String target, boolean snapshot, boolean revoked) {

    /** Same null repair as {@link EditRecord}: a group is only as safe as the entries it came from. */
    public JournalGroup {
        key = key == null ? "" : key;
        label = label == null ? "" : label;
        itemId = itemId == null ? "" : itemId;
        lastAuthor = lastAuthor == null ? "" : lastAuthor;
        latestEdit = latestEdit == null ? "" : latestEdit;
        target = target == null ? "" : target;
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, JournalGroup> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, group) -> {
                        buffer.writeUtf(group.key());
                        buffer.writeUtf(group.label());
                        buffer.writeUtf(group.itemId());
                        buffer.writeVarInt(group.edits());
                        buffer.writeUtf(group.lastAuthor());
                        buffer.writeVarLong(group.lastTime());
                        buffer.writeUtf(group.latestEdit());
                        buffer.writeUtf(group.target());
                        buffer.writeBoolean(group.snapshot());
                        buffer.writeBoolean(group.revoked());
                    },
                    buffer -> new JournalGroup(
                            buffer.readUtf(),
                            buffer.readUtf(),
                            buffer.readUtf(),
                            buffer.readVarInt(),
                            buffer.readUtf(),
                            buffer.readVarLong(),
                            buffer.readUtf(),
                            buffer.readUtf(),
                            buffer.readBoolean(),
                            buffer.readBoolean()));
}
