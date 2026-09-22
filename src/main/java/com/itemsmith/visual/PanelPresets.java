package com.itemsmith.visual;

import com.itemsmith.visual.PanelLayout.Align;
import com.itemsmith.visual.PanelLayout.Block;
import com.itemsmith.visual.PanelLayout.Corner;
import com.itemsmith.visual.PanelLayout.Frame;
import com.itemsmith.visual.PanelLayout.Rule;

import java.util.List;

/**
 * The panels offered ready-made.
 *
 * <p>Variety here is structural, not decorative. Five presets that all put a picture on the
 * left, a name beside it and a line underneath are one preset with five borders, and that is
 * what the first pass shipped. These differ in the things a reader notices first: whether
 * there is a picture at all and where it sits, whether the name is centred or ranged left,
 * whether the tags come before the text or after it, and how wide the whole thing is.</p>
 *
 * <p>Each is a value rather than a method, so the stack editor will be able to load one,
 * rearrange its blocks and save the result without any of this code changing.</p>
 */
public final class PanelPresets {

    private PanelPresets() {}

    private static final PanelLayout VANILLA =
            new PanelLayout(0, 0F, Corner.NONE, List.of(), List.of());

    public static PanelLayout of(ItemLabel.Theme theme) {
        return switch (theme) {

            // Untouched. The hook leaves before it ever gets here.
            case NONE -> VANILLA;

            // Width and wrapping, and nothing else. For an item with a job, not a story.
            case PLAIN -> new PanelLayout(160, 0.06F, Corner.NONE,
                    List.of(Block.rule(Rule.THIN)),
                    List.of());

            // A spec sheet: picture, name, a ruled head, square brackets at the corners.
            case FRAMED -> new PanelLayout(172, 0.10F, Corner.BRACKET,
                    List.of(Block.iconName(Frame.BRACKET, Align.LEFT), Block.rule(Rule.TICKED)),
                    List.of(Block.foot()));

            // Enchanted: the picture set in a lozenge, tags under the name, a gem on the rule.
            case ARCANE -> new PanelLayout(184, 0.14F, Corner.NOTCH,
                    List.of(Block.iconName(Frame.DIAMOND, Align.LEFT), Block.badges(Align.LEFT),
                            Block.rule(Rule.GEM)),
                    List.of(Block.foot()));

            // The full treatment, for something that goes in a display case. The head is
            // sandwiched between two rules rather than only sitting above one, which is what
            // separates it from the preset before it: a title block instead of a title line.
            case RELIC -> new PanelLayout(196, 0.18F, Corner.FLOURISH,
                    List.of(Block.rule(Rule.DOUBLE), Block.iconName(Frame.PLATE, Align.LEFT),
                            Block.rule(Rule.DOUBLE), Block.badges(Align.LEFT)),
                    List.of(Block.rule(Rule.THIN), Block.foot()));

            // A museum label: the object and its name centred together, ruled top and tail.
            // The two were rows of their own until the head became one thing -- the picture is
            // not always Itemsmith's to draw, and a preset that splits them leaves whatever
            // supplies it stranded above a name it has nothing to do with.
            case PLAQUE -> new PanelLayout(180, 0.12F, Corner.PIN,
                    List.of(Block.iconName(Frame.RUNIC, Align.CENTRE),
                            Block.rule(Rule.DOUBLE)),
                    List.of(Block.rule(Rule.THIN), Block.gap(2), Block.foot()));

            // A file card: no picture at all, narrow, dashed rules. Reads as paperwork, which
            // is exactly right for something issued rather than found.
            case DOSSIER -> new PanelLayout(150, 0.08F, Corner.BRACKET,
                    List.of(Block.name(Align.LEFT), Block.rule(Rule.DASHED),
                            Block.badges(Align.LEFT), Block.gap(2)),
                    List.of(Block.rule(Rule.DASHED), Block.foot()));

            // Ceremonial: wide, the tags centred on their own band between two rules.
            case BANNER -> new PanelLayout(210, 0.16F, Corner.FLOURISH,
                    List.of(Block.iconName(Frame.BRACKET, Align.LEFT), Block.rule(Rule.CHEVRON),
                            Block.badges(Align.CENTRE), Block.rule(Rule.THIN)),
                    List.of(Block.foot()));

            // Symmetrical: the object first, its name under it, the body held between two gems.
            case RUNE -> new PanelLayout(176, 0.15F, Corner.NOTCH,
                    List.of(Block.iconName(Frame.DIAMOND, Align.CENTRE), Block.badges(Align.CENTRE),
                            Block.rule(Rule.GEM)),
                    List.of(Block.rule(Rule.GEM), Block.foot()));

            // Understated: everything ranged left, and the tags kept to the bottom right where
            // a stamp would go on a receipt.
            case LEDGER -> new PanelLayout(164, 0.07F, Corner.NONE,
                    List.of(Block.iconName(Frame.NONE, Align.LEFT), Block.rule(Rule.THIN)),
                    List.of(Block.rule(Rule.THIN), Block.badges(Align.RIGHT)));
        };
    }
}
