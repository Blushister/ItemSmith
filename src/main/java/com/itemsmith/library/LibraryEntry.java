package com.itemsmith.library;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * One finished item, kept on purpose.
 *
 * <p>Distinct from a template, which is a starting point, and from a journal snapshot, which
 * is a side effect of having edited something. A library entry is a decision: this is the
 * reward, it is done, keep it until I say otherwise.</p>
 *
 * <p>The stack itself is not in here. It lives beside the entry as stored NBT and never
 * travels to a client -- the screen needs to show a row, not to hold a copy of every reward
 * on the server.</p>
 *
 * @param id        short code, unique, quotable in a log or a chat message
 * @param name      what staff called it
 * @param itemId    registry id of the base item, for the icon
 * @param author    who saved it
 * @param created   when
 * @param occasion  free text: the event it belongs to, or empty
 * @param copies    how many have been handed out
 * @param limit     0 for unlimited, otherwise the size of the edition
 */
public record LibraryEntry(String id, String name, String itemId, String author, long created,
                           String occasion, int copies, int limit) {

    public LibraryEntry {
        id = id == null ? "" : id;
        name = name == null ? "" : name;
        itemId = itemId == null ? "" : itemId;
        author = author == null ? "" : author;
        occasion = occasion == null ? "" : occasion;
    }

    /** True when the edition is finite and spent. */
    public boolean exhausted() {
        return limit > 0 && copies >= limit;
    }

    /** What the next copy handed out would be numbered. */
    public int nextEdition() {
        return copies + 1;
    }

    public LibraryEntry withCopies(int value) {
        return new LibraryEntry(id, name, itemId, author, created, occasion, value, limit);
    }

    /** Everything a search box should match, lower-cased once. */
    public String haystack() {
        return (id + " " + name + " " + author + " " + occasion + " " + itemId)
                .toLowerCase(java.util.Locale.ROOT);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, LibraryEntry> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, entry) -> {
                        buffer.writeUtf(entry.id());
                        buffer.writeUtf(entry.name());
                        buffer.writeUtf(entry.itemId());
                        buffer.writeUtf(entry.author());
                        buffer.writeVarLong(entry.created());
                        buffer.writeUtf(entry.occasion());
                        buffer.writeVarInt(entry.copies());
                        buffer.writeVarInt(entry.limit());
                    },
                    buffer -> new LibraryEntry(
                            buffer.readUtf(),
                            buffer.readUtf(),
                            buffer.readUtf(),
                            buffer.readUtf(),
                            buffer.readVarLong(),
                            buffer.readUtf(),
                            buffer.readVarInt(),
                            buffer.readVarInt()));
}
