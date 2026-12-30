package com.itemsmith.client.state;

import com.itemsmith.permission.PermissionNodes;
import com.itemsmith.visual.Aura;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.ItemSkin;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;

/**
 * The look of one item, kept to be given to another: aura, tooltip and skin, never stats.
 *
 * <p>Held by the client until it quits. Pasting only fills the editor, so the server judges it
 * on apply like any other edit.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class StyleClipboard {

    private record Style(@Nullable Aura aura, @Nullable ItemLabel label, @Nullable ItemSkin skin) {}

    private static Style held;

    private StyleClipboard() {}

    public static boolean isEmpty() {
        return held == null;
    }

    public static void copy(EditorState state) {
        held = new Style(copyOf(state.aura()), copyOf(state.label()), state.skin());
    }

    /** Takes over the parts the editor's permissions cover; the rest stays as it was. */
    public static void paste(EditorState state) {
        if (held == null) return;

        if (state.may(PermissionNodes.VISUALS)) {
            state.aura(copyOf(held.aura()));
            state.label(copyOf(held.label()));
        }
        if (state.may(PermissionNodes.APPEARANCE)) {
            state.skin(held.skin());
        }
    }

    private static Aura copyOf(@Nullable Aura aura) {
        return aura == null ? null : aura.copy();
    }

    private static ItemLabel copyOf(@Nullable ItemLabel label) {
        return label == null ? null : ItemLabel.fromTag(label.toTag());
    }
}
