package com.itemsmith.util;

import com.itemsmith.Itemsmith;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** The JSON files kept beside the world, written so that a crash cannot truncate one. */
public final class JsonStore {

    private JsonStore() {}

    /**
     * Writes beside the file, then swaps the two.
     *
     * @return false when nothing was saved and the caller should try again later
     */
    public static boolean write(Path file, String json) {
        Path draft = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.writeString(draft, json);
            try {
                Files.move(draft, file, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(draft, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            Itemsmith.LOGGER.error("[Itemsmith] Could not write {}.", file.getFileName(), e);
            return false;
        }
    }

    /** Keeps an unreadable file under another name: the next save would overwrite it. */
    public static void setAside(Path file, Exception cause) {
        Path kept = file.resolveSibling(file.getFileName() + ".broken");
        Itemsmith.LOGGER.error("[Itemsmith] Could not read {}; kept as {}.",
                file.getFileName(), kept.getFileName(), cause);
        try {
            Files.copy(file, kept, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Itemsmith.LOGGER.error("[Itemsmith] Could not keep a copy either.", e);
        }
    }
}
