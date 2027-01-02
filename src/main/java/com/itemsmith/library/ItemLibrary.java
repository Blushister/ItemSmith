package com.itemsmith.library;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.itemsmith.Itemsmith;
import com.itemsmith.ability.ItemRuntime;
import com.itemsmith.editor.ItemStamp;
import com.itemsmith.rule.ItemRules;
import com.itemsmith.util.JsonStore;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The shelf of finished rewards.
 *
 * <p>An event is prepared before it happens and handed out afterwards, often by someone else.
 * Everything the mod could do until now assumed the item was in your hand at the moment you
 * cared about it, which is exactly the assumption that breaks when thirty people are waiting
 * for the same sword.</p>
 *
 * <p>Stored beside the world rather than in the config directory, for the same reason as the
 * journal: a library describes one world's rewards, and restoring a backup should restore
 * them with it.</p>
 */
public final class ItemLibrary {

    private ItemLibrary() {}

    /** Entries kept at once. Generous; the point of the limit is to have one. */
    private static final int MAX_ENTRIES = 500;

    /** No I, O, 0 or 1: an id gets read aloud and typed from a screenshot. */
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int ID_LENGTH = 6;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Map<String, LibraryEntry> ENTRIES = new LinkedHashMap<>();

    /** The stacks themselves, as SNBT. Never sent to a client. */
    private static final Map<String, String> STACKS = new LinkedHashMap<>();

    private static Path entryFile;
    private static Path stackFile;
    private static boolean dirty;

    // -- lifecycle -----------------------------------------------------------

    public static void load(MinecraftServer server) {
        Path root = server.getWorldPath(LevelResource.ROOT);
        entryFile = root.resolve("itemsmith-library.json");
        stackFile = root.resolve("itemsmith-library-items.json");

        read(entryFile, new TypeToken<LinkedHashMap<String, LibraryEntry>>() {}.getType(),
                (Map<String, LibraryEntry> loaded) -> {
                    // Rebuilt rather than added as read: Gson can construct a record without
                    // going through its constructor, so the null repair there is not certain
                    // to have run.
                    loaded.forEach((id, entry) -> ENTRIES.put(id, new LibraryEntry(
                            entry.id(), entry.name(), entry.itemId(), entry.author(),
                            entry.created(), entry.occasion(), entry.copies(), entry.limit())));
                });

        read(stackFile, new TypeToken<LinkedHashMap<String, String>>() {}.getType(),
                (Map<String, String> loaded) -> STACKS.putAll(loaded));

        Itemsmith.LOGGER.info("[Itemsmith] Library loaded: {} entries.", ENTRIES.size());
    }

    @SuppressWarnings("unchecked")
    private static <T> void read(Path file, java.lang.reflect.Type type,
                                 java.util.function.Consumer<T> sink) {
        if (file == null || !Files.exists(file)) return;

        try (Reader reader = Files.newBufferedReader(file)) {
            T loaded = GSON.fromJson(reader, type);
            if (loaded != null) sink.accept(loaded);
        } catch (IOException | RuntimeException e) {
            // A corrupt library must not stop a server from starting. It is a shelf, not state.
            JsonStore.setAside(file, e);
        }
    }

    public static void save() {
        if (entryFile == null || !dirty) return;

        String entries;
        String stacks;
        synchronized (ENTRIES) {
            entries = GSON.toJson(ENTRIES);
            stacks = GSON.toJson(STACKS);
        }
        // The items first: an entry without its item could never be handed out.
        dirty = !(JsonStore.write(stackFile, stacks) && JsonStore.write(entryFile, entries));
    }

    public static void clear() {
        ENTRIES.clear();
        STACKS.clear();
        entryFile = null;
        stackFile = null;
        dirty = false;
    }

    public static int size() {
        return ENTRIES.size();
    }

    // -- shelf ---------------------------------------------------------------

    /**
     * Puts a copy of a stack on the shelf.
     *
     * @return the new entry, or null when the library is full
     */
    public static LibraryEntry put(ServerPlayer author, ItemStack stack,
                                   String name, String occasion, int limit) {
        if (stack.isEmpty() || ENTRIES.size() >= MAX_ENTRIES) return null;

        String id = freshId();
        String label = name == null || name.isBlank() ? displayName(stack) : name.trim();

        LibraryEntry entry = new LibraryEntry(id, label,
                BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                author.getGameProfile().getName(), System.currentTimeMillis(),
                occasion == null ? "" : occasion.trim(), 0, Math.max(0, limit));

        try {
            String snbt = stack.save(author.registryAccess()).toString();
            synchronized (ENTRIES) {
                ENTRIES.put(id, entry);
                STACKS.put(id, snbt);
            }
        } catch (RuntimeException e) {
            Itemsmith.LOGGER.warn("[Itemsmith] Could not store {} in the library.", id, e);
            return null;
        }

        dirty = true;
        Itemsmith.LOGGER.info("[Itemsmith][LIBRARY] {} saved {} as {}.",
                author.getGameProfile().getName(), label, id);
        return entry;
    }

    public static boolean remove(String id) {
        synchronized (ENTRIES) {
            if (ENTRIES.remove(id) == null) return false;
            STACKS.remove(id);
        }
        dirty = true;
        return true;
    }

    public static LibraryEntry get(String id) {
        return ENTRIES.get(id == null ? "" : id.toUpperCase(Locale.ROOT));
    }

    /** Entries matching a filter, newest first. */
    public static List<LibraryEntry> search(String filter, int limit) {
        String needle = filter == null ? "" : filter.toLowerCase(Locale.ROOT).trim();

        List<LibraryEntry> found = new ArrayList<>();
        synchronized (ENTRIES) {
            List<LibraryEntry> all = new ArrayList<>(ENTRIES.values());
            for (int i = all.size() - 1; i >= 0 && found.size() < limit; i--) {
                LibraryEntry entry = all.get(i);
                if (needle.isEmpty() || entry.haystack().contains(needle)) found.add(entry);
            }
        }
        return found;
    }

    /** Every id, for command completion. */
    public static List<String> ids() {
        return List.copyOf(ENTRIES.keySet());
    }

    // -- handing out ---------------------------------------------------------

    /**
     * Builds the next copy of an entry.
     *
     * <p>Stamped with the library id and its edition number as it leaves the shelf. That is
     * what makes a copy traceable back to the thing it came from, and what lets a reward say
     * "3 of 10" rather than just being another sword.</p>
     *
     * @return the stack, or empty when the entry is gone or the edition is spent
     */
    public static ItemStack mint(MinecraftServer server, String id) {
        LibraryEntry entry = get(id);
        if (entry == null || entry.exhausted()) return ItemStack.EMPTY;

        String snbt;
        synchronized (ENTRIES) {
            snbt = STACKS.get(entry.id());
        }
        if (snbt == null) return ItemStack.EMPTY;

        ItemStack stack;
        try {
            CompoundTag tag = TagParser.parseTag(snbt);
            stack = ItemStack.parse(server.registryAccess(), tag).orElse(ItemStack.EMPTY);
        } catch (Exception e) {
            Itemsmith.LOGGER.warn("[Itemsmith] Library entry {} could not be read back.", id, e);
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) return ItemStack.EMPTY;

        int edition = entry.nextEdition();
        // Tried in hand before it was put away: neither that owner nor that wear goes with it.
        ItemRules.releaseOwner(stack);
        ItemRuntime.reset(stack);
        boolean expires = ItemRules.expireHours(stack) > 0;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> {
            CompoundTag stamp = root.contains(ItemStamp.ROOT)
                    ? root.getCompound(ItemStamp.ROOT) : new CompoundTag();

            stamp.putString(ItemStamp.KEY_LIBRARY, entry.id());
            stamp.putInt(ItemStamp.KEY_EDITION, edition);
            // Its hours run from the day it is given, not from the day it was made.
            if (expires) stamp.putLong(ItemStamp.KEY_TIMESTAMP, System.currentTimeMillis());
            if (entry.limit() > 0) stamp.putInt(ItemStamp.KEY_EDITION_OF, entry.limit());
            if (!entry.occasion().isEmpty()) {
                stamp.putString(ItemStamp.KEY_OCCASION, entry.occasion());
            }
            root.put(ItemStamp.ROOT, stamp);
        });

        synchronized (ENTRIES) {
            ENTRIES.put(entry.id(), entry.withCopies(edition));
        }
        dirty = true;
        return stack;
    }

    // -- helpers -------------------------------------------------------------

    private static String displayName(ItemStack stack) {
        var name = stack.get(DataComponents.CUSTOM_NAME);
        return name == null ? stack.getHoverName().getString() : name.getString();
    }

    private static String freshId() {
        java.util.random.RandomGenerator random = new java.util.Random();

        for (int attempt = 0; attempt < 64; attempt++) {
            StringBuilder id = new StringBuilder(ID_LENGTH);
            for (int i = 0; i < ID_LENGTH; i++) {
                id.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
            if (!ENTRIES.containsKey(id.toString())) return id.toString();
        }

        // Thirty-two to the sixth is a lot of room; if sixty-four draws all collided the
        // library is not the thing that is wrong.
        return "X" + System.nanoTime() % 100000;
    }
}
