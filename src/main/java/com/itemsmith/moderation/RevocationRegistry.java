package com.itemsmith.moderation;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.itemsmith.Itemsmith;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Set;

/**
 * The standing list of revoked edits, applied to players as they come back.
 *
 * <p>A sweep can only reach players who are online. Without this, revoking an item would work
 * for whoever happened to be connected and quietly fail for everyone else -- which is worse
 * than not revoking at all, because staff would believe it was done.</p>
 *
 * <p>The cost when nothing has been revoked, which is the normal state of a server, is one
 * {@code isEmpty()} check per login. Nothing is scanned, nothing is read, no tag is touched.
 * The list only ever holds ids an operator explicitly revoked, so it stays small.</p>
 */
public final class RevocationRegistry {

    private RevocationRegistry() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "itemsmith-revoked.json";

    // A concurrent set rather than a synchronised one: this is read once per slot of every
    // container anybody opens, and written only when a staff member revokes something. Reads
    // take no lock at all; the cost of a write being slightly higher is invisible.
    private static final Set<String> REVOKED = ConcurrentHashMap.newKeySet();
    private static Path file;
    private static boolean dirty;

    // -- lifecycle -----------------------------------------------------------

    public static void load(MinecraftServer server) {
        file = server.getWorldPath(LevelResource.ROOT).resolve(FILE_NAME);
        REVOKED.clear();

        if (!Files.exists(file)) return;

        try (Reader reader = Files.newBufferedReader(file)) {
            List<String> loaded = GSON.fromJson(reader, new TypeToken<List<String>>() {}.getType());
            if (loaded != null) REVOKED.addAll(loaded);
            Itemsmith.LOGGER.info("[Itemsmith] {} revoked edits are being enforced.", REVOKED.size());
        } catch (IOException | RuntimeException e) {
            Itemsmith.LOGGER.error("[Itemsmith] Could not read the revocation list.", e);
        }
    }

    public static void save() {
        if (file == null || !dirty) return;

        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(List.copyOf(REVOKED), writer);
            dirty = false;
        } catch (IOException e) {
            Itemsmith.LOGGER.error("[Itemsmith] Could not write the revocation list.", e);
        }
    }

    public static void clear() {
        REVOKED.clear();
        file = null;
        dirty = false;
    }

    // -- use -----------------------------------------------------------------

    public static void revoke(String editId) {
        if (editId == null || editId.isEmpty()) return;
        REVOKED.add(editId);
        dirty = true;
    }

    /** Lifts a revocation, for the case where it was issued in error. */
    public static boolean restore(String editId) {
        boolean removed = REVOKED.remove(editId);
        if (removed) {
            dirty = true;
            // The total described an enforcement that no longer exists; keeping it would
            // have it reappear, stale, against a later revocation of the same item.
            DestructionLedger.forget(editId);
        }
        return removed;
    }

    public static boolean isRevoked(String editId) {
        return editId != null && REVOKED.contains(editId);
    }

    /** True when nothing is revoked, which is the normal state and the cheap path. */
    public static boolean isEmpty() {
        return REVOKED.isEmpty();
    }

    /**
     * Whether this stack is one of the revoked ones.
     *
     * <p>Asked on every container opening and every item pickup, so the empty case answers
     * without reading the stack at all.</p>
     */
    public static boolean covers(ItemStack stack) {
        return matchedKey(stack) != null;
    }

    /**
     * Which revocation covers this stack, or null.
     *
     * <p>Same cost as asking whether it is covered at all, and it is what the ledger needs
     * to credit the destruction to the right revocation.</p>
     */
    public static String matchedKey(ItemStack stack) {
        if (REVOKED.isEmpty()) return null;

        return ItemTracker.matchedKey(stack, REVOKED);
    }

    public static int size() {
        return REVOKED.size();
    }

    /**
     * Applies every outstanding revocation to a player who has just joined.
     *
     * @return how many stacks were removed, zero in the overwhelming majority of logins
     */
    public static int applyOnJoin(ServerPlayer player) {
        // The early exit is the point: on a server where nothing was ever revoked, a login
        // costs exactly this one check.
        if (REVOKED.isEmpty()) return 0;

        return ItemTracker.purgeAll(player, REVOKED);
    }
}
