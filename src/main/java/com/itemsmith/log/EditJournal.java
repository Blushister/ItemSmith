package com.itemsmith.log;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.itemsmith.Itemsmith;
import com.itemsmith.ability.AbilityStorage;
import com.itemsmith.editor.ItemStamp;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The searchable record of every edit the editor has applied.
 *
 * <p>The old audit log wrote to the server log file, which answers no question anyone
 * actually asks. "Who made this sword?" and "what did this staff member hand out last night?"
 * need a list you can filter, so the journal keeps one.</p>
 *
 * <p>Stored beside the world rather than in the config directory: a journal describes what
 * happened in one world, and restoring a backup should restore its history with it.</p>
 */
public final class EditJournal {

    private EditJournal() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "itemsmith-journal.json";
    private static final String SNAPSHOT_FILE = "itemsmith-snapshots.json";

    /** Kept bounded: a busy event night must not turn into an unbounded file. */
    private static final int MAX_ENTRIES = 5000;

    /**
     * How many recent edits keep a full copy of the item.
     *
     * <p>Snapshots are what make "hand me that back" possible, and they are the only heavy
     * thing here -- a fully built item is a kilobyte of NBT. Refunds are always about
     * something that happened recently, while a forensic lookup only needs to know who made
     * it, so the snapshots are capped far below the journal itself.</p>
     */
    private static final int MAX_SNAPSHOTS = 250;

    private static final List<EditRecord> ENTRIES = Collections.synchronizedList(new ArrayList<>());

    /** Edit id to the item as SNBT, newest last. Bounded by {@link #MAX_SNAPSHOTS}. */
    private static final java.util.LinkedHashMap<String, String> SNAPSHOTS =
            new java.util.LinkedHashMap<>();

    private static Path file;
    private static Path snapshotFile;
    private static boolean dirty;

    // -- lifecycle -----------------------------------------------------------

    public static void load(MinecraftServer server) {
        file = server.getWorldPath(LevelResource.ROOT).resolve(FILE_NAME);
        snapshotFile = server.getWorldPath(LevelResource.ROOT).resolve(SNAPSHOT_FILE);
        ENTRIES.clear();
        SNAPSHOTS.clear();
        loadSnapshots();

        if (!Files.exists(file)) return;

        try (Reader reader = Files.newBufferedReader(file)) {
            List<EditRecord> loaded = GSON.fromJson(reader,
                    new TypeToken<List<EditRecord>>() {}.getType());
            // Rebuilt rather than added as read: Gson can construct a record without going
            // through its constructor, so the null repair there is not guaranteed to have run.
            if (loaded != null) {
                for (EditRecord entry : loaded) {
                    ENTRIES.add(new EditRecord(entry.editId(), entry.author(), entry.authorId(),
                            entry.timestamp(), entry.itemId(), entry.itemName(),
                            entry.abilities(), entry.lineage(),
                            entry.kind(), entry.subject()));
                }
            }
            Itemsmith.LOGGER.info("[Itemsmith] Journal loaded: {} entries.", ENTRIES.size());
        } catch (IOException | RuntimeException e) {
            // A corrupt journal must not stop a server from starting; it is a record, not state.
            Itemsmith.LOGGER.error("[Itemsmith] Could not read the journal; starting a fresh one.", e);
        }
    }

    public static void save() {
        if (file == null || !dirty) return;

        try (Writer writer = Files.newBufferedWriter(file)) {
            synchronized (ENTRIES) {
                GSON.toJson(ENTRIES, writer);
            }
        } catch (IOException e) {
            Itemsmith.LOGGER.error("[Itemsmith] Could not write the journal.", e);
        }

        try (Writer writer = Files.newBufferedWriter(snapshotFile)) {
            synchronized (SNAPSHOTS) {
                GSON.toJson(SNAPSHOTS, writer);
            }
        } catch (IOException e) {
            Itemsmith.LOGGER.error("[Itemsmith] Could not write the snapshots.", e);
        }

        dirty = false;
    }

    private static void loadSnapshots() {
        if (snapshotFile == null || !Files.exists(snapshotFile)) return;

        try (Reader reader = Files.newBufferedReader(snapshotFile)) {
            java.util.Map<String, String> loaded = GSON.fromJson(reader,
                    new TypeToken<java.util.LinkedHashMap<String, String>>() {}.getType());
            if (loaded != null) SNAPSHOTS.putAll(loaded);
        } catch (IOException | RuntimeException e) {
            // A lost snapshot costs a refund, not a server. Carry on with the journal alone.
            Itemsmith.LOGGER.error("[Itemsmith] Could not read the snapshots.", e);
        }
    }

    public static void clear() {
        ENTRIES.clear();
        SNAPSHOTS.clear();
        file = null;
        snapshotFile = null;
        dirty = false;
    }

    // -- recording -----------------------------------------------------------

    /** Adds a line for an edit that has just been applied. */
    public static void record(ServerPlayer author, ItemStack result, UUID editId) {
        var name = result.get(DataComponents.CUSTOM_NAME);

        EditRecord entry = EditRecord.edit(
                editId.toString(),
                author.getGameProfile().getName(),
                author.getUUID().toString(),
                System.currentTimeMillis(),
                BuiltInRegistries.ITEM.getKey(result.getItem()).toString(),
                name == null ? "" : name.getString(),
                AbilityStorage.read(result).size(),
                ItemStamp.lineageOf(result));

        add(entry);

        storeSnapshot(author, result, editId.toString());
        dirty = true;
    }

    /**
     * Writes down that a copy was handed to somebody.
     *
     * <p>Keyed on the library id rather than a lineage: every copy of a reward is the same
     * reward, and the question after an event is about the reward, not about one sword.</p>
     */
    public static void handout(ServerPlayer author, ServerPlayer recipient, ItemStack given,
                               String libraryId, int edition) {
        if (!com.itemsmith.config.ItemsmithConfig.INSTANCE.handoutLogEnabled.get()) return;

        var name = given.get(DataComponents.CUSTOM_NAME);

        add(new EditRecord(
                libraryId + "#" + edition,
                author.getGameProfile().getName(),
                author.getUUID().toString(),
                System.currentTimeMillis(),
                BuiltInRegistries.ITEM.getKey(given.getItem()).toString(),
                name == null ? "" : name.getString(),
                AbilityStorage.read(given).size(),
                libraryId,
                EditRecord.Kind.HANDOUT,
                recipient.getGameProfile().getName()));

        dirty = true;
    }

    /** Appends a prepared entry, dropping the oldest once the journal is full. */
    static void add(EditRecord entry) {
        synchronized (ENTRIES) {
            ENTRIES.add(entry);
            while (ENTRIES.size() > MAX_ENTRIES) ENTRIES.remove(0);
        }
    }

    /** Keeps a copy of the finished item so it can be handed back later. */
    private static void storeSnapshot(ServerPlayer author, ItemStack result, String editId) {
        try {
            var tag = result.save(author.registryAccess());
            synchronized (SNAPSHOTS) {
                SNAPSHOTS.put(editId, tag.toString());
                var iterator = SNAPSHOTS.keySet().iterator();
                while (SNAPSHOTS.size() > MAX_SNAPSHOTS && iterator.hasNext()) {
                    iterator.next();
                    iterator.remove();
                }
            }
        } catch (RuntimeException e) {
            // Never let a snapshot failure cost the edit itself: the item is already applied.
            Itemsmith.LOGGER.warn("[Itemsmith] Could not snapshot edit {}.", editId, e);
        }
    }

    /**
     * Rebuilds a stored item.
     *
     * @return the stack, or empty when the edit is older than the snapshot window
     */
    public static ItemStack snapshot(MinecraftServer server, String editId) {
        String snbt;
        synchronized (SNAPSHOTS) {
            snbt = SNAPSHOTS.get(editId);
        }
        if (snbt == null) return ItemStack.EMPTY;

        try {
            var tag = net.minecraft.nbt.TagParser.parseTag(snbt);
            return ItemStack.parse(server.registryAccess(), tag).orElse(ItemStack.EMPTY);
        } catch (Exception e) {
            Itemsmith.LOGGER.warn("[Itemsmith] Snapshot for {} could not be read back.", editId, e);
            return ItemStack.EMPTY;
        }
    }

    /** Whether an edit is recent enough to still be reproducible. */
    public static boolean hasSnapshot(String editId) {
        synchronized (SNAPSHOTS) {
            return SNAPSHOTS.containsKey(editId);
        }
    }

    // -- querying ------------------------------------------------------------

    /**
     * The most recent entries matching a filter, newest first.
     *
     * @param filter matched against author, item id, custom name and edit id; blank matches all
     * @param limit  how many to return
     */
    public static List<EditRecord> search(String filter, int limit) {
        String needle = filter == null ? "" : filter.toLowerCase(Locale.ROOT).trim();
        List<EditRecord> matches = new ArrayList<>();

        synchronized (ENTRIES) {
            for (int i = ENTRIES.size() - 1; i >= 0 && matches.size() < limit; i--) {
                EditRecord entry = ENTRIES.get(i);
                if (needle.isEmpty() || entry.haystack().contains(needle)) matches.add(entry);
            }
        }
        return matches;
    }

    /** The entry an item's stamp points at, so a stack in hand can be traced to its author. */
    public static EditRecord find(ItemStack stack) {
        var stamp = ItemStamp.read(stack);
        if (stamp == null) return null;

        String editId = stamp.getString(ItemStamp.KEY_EDIT_ID);
        if (editId.isEmpty()) return null;

        synchronized (ENTRIES) {
            for (int i = ENTRIES.size() - 1; i >= 0; i--) {
                if (ENTRIES.get(i).editId().equals(editId)) return ENTRIES.get(i);
            }
        }
        return null;
    }

    public static int size() {
        return ENTRIES.size();
    }

    // -- grouping ------------------------------------------------------------

    /** How the summary view collapses the journal. */
    public enum Grouping { ITEM, TYPE, RECIPIENT, NONE }

    /** Which entries a view is about. */
    public enum Scope { ALL, EDITS, HANDOUTS }

    private static boolean inScope(EditRecord entry, Scope scope) {
        return switch (scope) {
            case ALL -> true;
            case EDITS -> entry.kind() == EditRecord.Kind.EDIT;
            case HANDOUTS -> entry.kind() == EditRecord.Kind.HANDOUT;
        };
    }

    /**
     * The journal collapsed into one row per thing rather than one per event.
     *
     * <p>Entries are walked newest first and the first one seen for a key wins, so a group
     * reports its most recent state -- the name it currently has, who last touched it -- which
     * is what a staff member is looking at the list to find out.</p>
     */
    public static List<JournalGroup> groups(String filter, Grouping grouping, int limit) {
        return groups(filter, grouping, Scope.ALL, limit);
    }

    public static List<JournalGroup> groups(String filter, Grouping grouping,
                                            Scope scope, int limit) {
        String needle = filter == null ? "" : filter.toLowerCase(Locale.ROOT).trim();

        java.util.LinkedHashMap<String, JournalGroup> groups = new java.util.LinkedHashMap<>();

        synchronized (ENTRIES) {
            for (int i = ENTRIES.size() - 1; i >= 0; i--) {
                EditRecord entry = ENTRIES.get(i);
                if (!inScope(entry, scope)) continue;
                if (!needle.isEmpty() && !entry.haystack().contains(needle)) continue;

                String key = keyOf(entry, grouping);
                JournalGroup existing = groups.get(key);

                if (existing == null) {
                    if (groups.size() >= limit) continue;
                    String target = targetOf(entry, grouping);
                    groups.put(key, new JournalGroup(key,
                            entry.itemName().isEmpty() ? entry.itemId() : entry.itemName(),
                            entry.itemId(), 1, entry.author(), entry.timestamp(),
                            entry.editId(), target, hasSnapshot(entry.editId()),
                            com.itemsmith.moderation.RevocationRegistry.isRevoked(target)));
                } else {
                    // Only the count grows: everything else already describes the newest edit.
                    groups.put(key, new JournalGroup(existing.key(), existing.label(),
                            existing.itemId(), existing.edits() + 1, existing.lastAuthor(),
                            existing.lastTime(), existing.latestEdit(), existing.target(),
                            existing.snapshot(), existing.revoked()));
                }
            }
        }
        return List.copyOf(groups.values());
    }

    /** Every entry belonging to one group, newest first. */
    public static List<EditRecord> history(String key, Grouping grouping, int limit) {
        return history(key, grouping, Scope.ALL, limit);
    }

    public static List<EditRecord> history(String key, Grouping grouping,
                                           Scope scope, int limit) {
        List<EditRecord> history = new ArrayList<>();
        if (key == null || key.isEmpty()) return history;

        synchronized (ENTRIES) {
            for (int i = ENTRIES.size() - 1; i >= 0 && history.size() < limit; i--) {
                EditRecord entry = ENTRIES.get(i);
                if (inScope(entry, scope) && key.equals(keyOf(entry, grouping))) {
                    history.add(entry);
                }
            }
        }
        return history;
    }

    private static String keyOf(EditRecord entry, Grouping grouping) {
        return switch (grouping) {
            case ITEM -> entry.lineage().isEmpty() ? legacyKey(entry) : entry.lineage();
            case RECIPIENT -> entry.subject().isEmpty() ? entry.author() : entry.subject();
            case TYPE -> entry.itemId();
            case NONE -> entry.editId();
        };
    }

    /**
     * A stand-in identity for entries written before items carried one.
     *
     * <p>Keying those on their edit id would be exact and useless: one row per pass, which is
     * the unreadable list the grouping exists to replace. Base item plus name is the closest
     * thing to an identity such an entry has. It can merge two swords that happened to share
     * a name, so it is a guess -- but only ever about entries that predate the real id, and
     * every edit made from now on carries one.</p>
     */
    private static String legacyKey(EditRecord entry) {
        return "~" + entry.itemId() + "|" + entry.itemName();
    }

    /**
     * What locating and revoking should match on for a row.
     *
     * <p>Empty when the row is not a single item -- a whole item type is not something you
     * revoke. An entry with no lineage falls back to its edit id, which is stamped into the
     * item itself and so still finds the copy currently in circulation.</p>
     */
    private static String targetOf(EditRecord entry, Grouping grouping) {
        if (grouping != Grouping.ITEM) return "";
        return entry.lineage().isEmpty() ? entry.editId() : entry.lineage();
    }
}
