package com.itemsmith.editor;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The ids of the attribute modifiers an edit writes.
 *
 * <p>The game counts two modifiers with one id as one, whatever items they are on, so a
 * chestplate and leggings sharing an id give only the bonus of the last one put on.</p>
 */
public final class ModifierIds {

    /** What versions up to 0.4.0 wrote: the same ids on every item they edited. */
    private static final Pattern SHARED = Pattern.compile("modifier_\\d+");

    private ModifierIds() {}

    /** Whether a modifier's own id can stay on it. */
    public static boolean keeps(@Nullable ResourceLocation id) {
        return id != null
                && !(id.getNamespace().equals("itemsmith") && SHARED.matcher(id.getPath()).matches());
    }

    /** An id no other edit writes, stable for as long as the session lasts. */
    public static ResourceLocation fresh(UUID session, int index) {
        return ResourceLocation.fromNamespaceAndPath("itemsmith",
                "modifier_" + session.toString().replace("-", "") + "_" + index);
    }
}
