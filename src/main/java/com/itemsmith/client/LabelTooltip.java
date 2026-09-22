package com.itemsmith.client;

import com.itemsmith.client.tooltip.LabelFacts;
import com.itemsmith.visual.PanelLayout;
import com.itemsmith.visual.ItemLabel;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * The lines a labelled item adds about itself.
 *
 * <p>These used to be drawn per theme, each one bringing its own chrome: a box made of
 * box-drawing characters, a glyph in front of every line, an indent. That was the only way to
 * decorate a tooltip before the panel existed, and it was wrong twice over once it did. The
 * chrome showed up underneath the real panel, and because the chrome and the facts were
 * chosen by the same switch, a theme the switch had never heard of produced no lines at all
 * -- so a preset added later silently lost every toggle the label had.</p>
 *
 * <p>So the lines no longer know which preset draws them. They are facts, the same facts in
 * the same order for every decorated preset, and the panel is what makes one look unlike
 * another. The only question left is whether a fact is already on show as a tag.</p>
 *
 * <p>Built as a list rather than drawn, so the same code serves the real tooltip and the
 * editor's preview.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class LabelTooltip {

    private LabelTooltip() {}

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());

    /** The lines a label adds, in order. Empty when it has nothing to say. */
    public static List<Component> lines(ItemStack stack, ItemLabel label) {
        List<Component> lines = new ArrayList<>();
        if (label == null || !label.speaks()) return lines;

        PanelLayout layout = label.panel();
        LabelFacts facts = LabelFacts.of(stack, label);
        Style accent = Style.EMPTY.withColor(TextColor.fromRgb(label.color()));

        // A fact the panel already shows as a tag is not printed again underneath it. When a
        // preset has no tag row, or the occasion was too long to be one, the line is the only
        // place it appears and it is printed here.
        //
        // Simply Tooltips is always counted as having tags. It is handed them whatever the
        // preset's rows say, because its window has a place for them and the preset's rows
        // describe a panel it is not drawing -- so without this the occasion came out twice
        // there, once as a line and once as a tag.
        boolean tagged = layout.hasBadges()
                || com.itemsmith.compat.TooltipHosts.hostFor(label)
                        == com.itemsmith.compat.TooltipHost.SIMPLY_TOOLTIPS;

        if (label.showOccasion() && !facts.occasion().isEmpty()
                && !(tagged && facts.badgesOccasion(label))) {
            lines.add(Component.literal(facts.occasion()).withStyle(accent));
        }

        if (label.showEdition() && facts.edition() > 0
                && !(tagged && facts.badgesEdition(label))) {
            lines.add(Component.literal(facts.editionText()).withStyle(ChatFormatting.GRAY));
        }

        if (label.showOrigin() && !facts.author().isEmpty()) {
            lines.add(Component.translatable("itemsmith.label.by", facts.author(),
                            facts.when() > 0 ? STAMP.format(Instant.ofEpochMilli(facts.when())) : "")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }

        // Free lines come last, after the facts. They are commentary on the item, and reading
        // commentary before the thing it is about is the wrong way round.
        for (String line : label.lines()) {
            if (!line.isBlank()) lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }
}
