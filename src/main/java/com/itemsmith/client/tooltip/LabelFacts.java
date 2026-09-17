package com.itemsmith.client.tooltip;

import com.itemsmith.editor.ItemStamp;
import com.itemsmith.visual.ItemLabel;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What a labelled item has to say about itself, read once.
 *
 * <p>The panel and the body lines both need these facts, and they need to agree about them.
 * When each worked them out for itself the two drifted: the panel badged an edition while the
 * body printed the same edition again underneath, and the panel read the occasion off the
 * stamp while the body preferred the one typed in the editor. Reading them in one place and
 * asking that place what is already on show is what keeps a fact from appearing twice.</p>
 *
 * <p>The longest badge a panel can hold is eighteen characters. Past that an occasion is
 * prose, not a tag, and belongs on a line of its own where it can wrap.</p>
 */
@OnlyIn(Dist.CLIENT)
public record LabelFacts(String occasion, int edition, int editionOf, String author, long when) {

    private static final int BADGE_LIMIT = 18;

    public static LabelFacts of(ItemStack stack, ItemLabel label) {
        CompoundTag stamp = ItemStamp.read(stack);
        if (stamp == null) return new LabelFacts("", 0, 0, "", 0L);

        // What the editor typed wins over what the shelf stamped: it is the later decision.
        String occasion = label != null && !label.occasion().isEmpty()
                ? label.occasion() : stamp.getString(ItemStamp.KEY_OCCASION);

        return new LabelFacts(occasion,
                stamp.getInt(ItemStamp.KEY_EDITION),
                stamp.getInt(ItemStamp.KEY_EDITION_OF),
                stamp.getString(ItemStamp.KEY_AUTHOR),
                stamp.getLong(ItemStamp.KEY_TIMESTAMP));
    }

    /** Whether the edition would be shown as a tag rather than as a line. */
    public boolean badgesEdition(ItemLabel label) {
        return label != null && label.showEdition() && edition > 0;
    }

    /** Whether the occasion is short enough to be a tag. */
    public boolean badgesOccasion(ItemLabel label) {
        return label != null && label.showOccasion()
                && !occasion.isEmpty() && occasion.length() <= BADGE_LIMIT;
    }

    /** The tags themselves, in the order a panel draws them. */
    public List<Component> badges(ItemLabel label) {
        List<Component> badges = new ArrayList<>(2);

        if (badgesEdition(label)) {
            badges.add(Component.literal(editionText()).withStyle(ChatFormatting.BOLD));
        }
        if (badgesOccasion(label)) {
            badges.add(Component.literal(occasion.toUpperCase(Locale.ROOT)));
        }
        return badges;
    }

    /** "3 / 10" for a finite edition, "n&ordm; 3" for an open one. */
    public String editionText() {
        return editionOf > 0 ? edition + " / " + editionOf : "nº " + edition;
    }
}
