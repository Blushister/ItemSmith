package com.itemsmith.compat;

/**
 * Who owns the tooltip window when several mods want to draw it.
 *
 * <p>The bug this exists to prevent is not subtle: two mods both deciding to restyle a
 * tooltip means the item's name drawn twice, one frame inside another, and nobody at fault.
 * So the window has exactly one owner, chosen once at client start, and the others contribute
 * content to it instead of painting over it.</p>
 *
 * <p>Simply Tooltips wins over Legendary Tooltips when both are installed, because it takes a
 * whole description of what to draw through a public interface, so Itemsmith's presets,
 * colours, tags and rows survive intact. Legendary Tooltips takes only colours, so deferring
 * to it keeps its frame and loses our shape. Our own renderer is the fallback, and on a
 * server with neither mod it is what everybody sees.</p>
 */
public enum TooltipHost {

    /** Itemsmith draws its own panel, head, rules and corner marks. */
    ITEMSMITH,

    /** Simply Tooltips draws the window from a description Itemsmith hands it. */
    SIMPLY_TOOLTIPS,

    /** Legendary Tooltips draws its frame, tinted with the item's own colours. */
    LEGENDARY_TOOLTIPS;

    /** What the config asks for, which is usually to work it out. */
    public enum Preference { AUTO, ITEMSMITH, SIMPLY_TOOLTIPS, LEGENDARY_TOOLTIPS }

    public static final String SIMPLY_ID = "simplytooltips";
    public static final String LEGENDARY_ID = "legendarytooltips";

    /**
     * What an item actually asks for, given what it says and what the server prefers.
     *
     * <p>Two levels, because the two answer different questions. The item's choice is a design
     * decision made by whoever built it; the server's is a house style for everything that has
     * no opinion. An item saying {@code AUTO} is an item that was never asked, so the house
     * style applies -- and a house style of {@code AUTO} in turn means whichever tooltip mod
     * happens to be installed.</p>
     */
    public static Preference effective(Preference item, Preference configured) {
        if (item != null && item != Preference.AUTO) return item;
        return configured == null ? Preference.ITEMSMITH : configured;
    }

    /**
     * Picks the owner.
     *
     * <p>Kept as a function of its inputs rather than reading the mod list itself, so the rule
     * can be tested without a game around it. A preference for a mod that is not installed
     * falls back to working it out, because the alternative is a tooltip that silently stops
     * being drawn when somebody removes a mod from the pack.</p>
     */
    public static TooltipHost choose(boolean simplyPresent, boolean legendaryPresent,
                                     Preference preference) {
        if (preference == null) preference = Preference.AUTO;

        switch (preference) {
            case ITEMSMITH -> {
                return ITEMSMITH;
            }
            case SIMPLY_TOOLTIPS -> {
                if (simplyPresent) return SIMPLY_TOOLTIPS;
            }
            case LEGENDARY_TOOLTIPS -> {
                if (legendaryPresent) return LEGENDARY_TOOLTIPS;
            }
            default -> {
            }
        }

        if (simplyPresent) return SIMPLY_TOOLTIPS;
        if (legendaryPresent) return LEGENDARY_TOOLTIPS;
        return ITEMSMITH;
    }

    /**
     * True when Itemsmith paints the window itself: the background and the border gradient.
     *
     * <p>Only its own renderer. Both other mods draw a frame of their own, and a second
     * opinion on those colours is a frame drawn inside a frame.</p>
     */
    public boolean drawsOwnPanel() {
        return this == ITEMSMITH;
    }

    /**
     * True when Itemsmith still builds the rows inside the window.
     *
     * <p>True for Legendary Tooltips as well as for our own renderer, because Legendary
     * Tooltips restyles a window without deciding what goes in it: the head row, the rules and
     * the tags are still ours, and only the frame around them changes hands. Simply Tooltips
     * is the opposite -- it is handed the whole description and draws every part of it, so
     * anything added here would land on top of what it already drew.</p>
     */
    public boolean buildsRows() {
        return this != SIMPLY_TOOLTIPS;
    }

    /**
     * True when Itemsmith draws the head of the tooltip: the picture and the name.
     *
     * <p>Only its own renderer, and this is narrower than {@link #buildsRows()} on purpose.
     * Legendary Tooltips puts a spinning item model at the top of the list and leaves the
     * game's name line beneath it, so a panel that adds a picture and a name of its own comes
     * out with two of each. It still contributes its rules, its tags and its foot -- what it
     * gives up is the one row the other mod was always going to draw anyway.</p>
     *
     * <p>Whoever does not draw the head must also leave the name line where it is. Taking it
     * out while somebody else owns the head is how an item ends up with no name at all, which
     * is worse than having two.</p>
     */
    public boolean redrawsName() {
        return this == ITEMSMITH;
    }
}
