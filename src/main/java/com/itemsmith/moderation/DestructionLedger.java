package com.itemsmith.moderation;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.itemsmith.Itemsmith;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What a revocation has actually caught, as opposed to what it asked for.
 *
 * <p>Until now a revocation was invisible after the click. Staff saw how many copies were
 * taken from players who happened to be online at that second, and then nothing, forever.
 * Whether the other twenty-three had been destroyed over the following month or were still
 * sitting in chests was unknowable, which made "is it dealt with?" an unanswerable question.
 * This records every copy the enforcement destroys, whichever of the four paths destroyed it,
 * so the answer becomes a number.</p>
 *
 * <p>The count is deliberately <em>conservative</em>, and it has to be read that way. A copy
 * can leave the world without passing through here: burned, dropped in the void, despawned,
 * caught in a rollback. So "seven destroyed of thirty" means seven are certainly gone and
 * twenty-three are unaccounted for. It never means twenty-three still exist, and nothing here
 * should ever be used to decide that a revocation can stop being enforced.</p>
 *
 * <p>The edition numbers are kept alongside the count because they are the part a human can
 * act on: knowing that numbers four and nine are gone is what lets staff answer a player
 * asking whether their copy is still the rarest one.</p>
 */
public final class DestructionLedger {

    private DestructionLedger() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "itemsmith-destroyed.json";

    private static final Map<String, Tally> TALLIES = new ConcurrentHashMap<>();
    private static Path file;
    private static volatile boolean dirty;

    /**
     * One revocation's running total.
     *
     * @param destroyed   how many copies the enforcement has destroyed, counting stack sizes
     * @param editionSize the size of the edition, or 0 when it was never a finite one
     * @param editions    which numbered copies are accounted for
     * @param lastAt      when the most recent one died
     */
    public record Tally(int destroyed, int editionSize, Set<Integer> editions, long lastAt) {

        public Tally {
            // Gson builds a record without running any of the normalising a constructor would
            // do, so entries are rebuilt through here on load rather than trusted as read.
            editions = editions == null ? Set.of() : Set.copyOf(new TreeSet<>(editions));
        }

        /** How many are unaccounted for, or -1 when the edition was open-ended. */
        public int unaccounted() {
            return editionSize > 0 ? Math.max(0, editionSize - destroyed) : -1;
        }
    }

    // -- lifecycle -----------------------------------------------------------

    public static void load(MinecraftServer server) {
        file = server.getWorldPath(LevelResource.ROOT).resolve(FILE_NAME);
        TALLIES.clear();
        dirty = false;

        if (!Files.exists(file)) return;

        try (Reader reader = Files.newBufferedReader(file)) {
            Map<String, Tally> loaded = GSON.fromJson(
                    reader, new TypeToken<LinkedHashMap<String, Tally>>() {}.getType());
            if (loaded == null) return;

            loaded.forEach((key, tally) -> {
                if (key != null && !key.isEmpty() && tally != null) {
                    TALLIES.put(key, new Tally(tally.destroyed(), tally.editionSize(),
                            tally.editions(), tally.lastAt()));
                }
            });
            Itemsmith.LOGGER.info("[Itemsmith] Destruction ledger loaded: {} revocation(s) tracked.",
                    TALLIES.size());
        } catch (IOException | RuntimeException e) {
            Itemsmith.LOGGER.error("[Itemsmith] Could not read the destruction ledger.", e);
        }
    }

    public static void save() {
        if (file == null || !dirty) return;

        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(new LinkedHashMap<>(TALLIES), writer);
            dirty = false;
        } catch (IOException e) {
            Itemsmith.LOGGER.error("[Itemsmith] Could not write the destruction ledger.", e);
        }
    }

    public static void clear() {
        TALLIES.clear();
        file = null;
        dirty = false;
    }

    // -- use -----------------------------------------------------------------

    /**
     * Notes that one stack was destroyed by the enforcement of {@code key}.
     *
     * <p>Called from all four destruction paths, always before the stack is cleared, since
     * the edition number has to be read off it.</p>
     */
    public static void record(String key, ItemStack stack) {
        if (key == null || key.isEmpty() || stack.isEmpty()) return;

        int edition = ItemTracker.editionOf(stack);
        int size = ItemTracker.editionSizeOf(stack);
        int count = stack.getCount();
        long now = System.currentTimeMillis();

        TALLIES.compute(key, (unused, previous) -> {
            Set<Integer> editions = new TreeSet<>();
            int destroyed = count;
            int editionSize = size;

            if (previous != null) {
                editions.addAll(previous.editions());
                destroyed += previous.destroyed();
                // A copy that lost its edition_of should not shrink an edition we already know.
                editionSize = Math.max(editionSize, previous.editionSize());
            }
            if (edition > 0) editions.add(edition);

            return new Tally(destroyed, editionSize, editions, now);
        });
        dirty = true;
    }

    /** What has been destroyed for this revocation, or null when nothing has. */
    public static Tally tally(String key) {
        return key == null ? null : TALLIES.get(key);
    }

    /** Forgets one revocation's total, for when the revocation itself is lifted. */
    public static boolean forget(String key) {
        boolean had = TALLIES.remove(key) != null;
        if (had) dirty = true;
        return had;
    }

    public static int size() {
        return TALLIES.size();
    }
}
