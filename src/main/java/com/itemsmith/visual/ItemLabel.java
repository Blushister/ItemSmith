package com.itemsmith.visual;

import net.minecraft.nbt.CompoundTag;

import java.util.Locale;

/**
 * How an item introduces itself.
 *
 * <p>A reward is only partly its stats. The rest is what the tooltip says about where it came
 * from -- who made it, for what, and which copy this is -- and vanilla has no way to say any
 * of that. This is the part of "unique" that a player actually reads.</p>
 *
 * <p>Every line is optional and the whole thing defaults to off, because an item that
 * announces its provenance is right for a trophy and wrong for a refunded pickaxe.</p>
 */
public final class ItemLabel {

    /** Lines of one's own. A tooltip is not a place to write an essay. */
    public static final int MAX_LINES = 6;

    /**
     * How the extra lines are dressed.
     *
     * <p>Not colour schemes: each is a different amount of ceremony. The choice between them
     * is really a choice about how much attention the item is asking for.</p>
     */
    public enum Theme {

        /** Nothing added at all. Vanilla, and the default. */
        NONE,

        /** Plain lines, no decoration. For an item that has a job rather than a story. */
        PLAIN,

        /** A ruled block with a heading, the way a spec sheet reads. */
        FRAMED,

        /** Accented, with glyph bullets. Reads as enchanted. */
        ARCANE,

        /** The full treatment: a title bar, the occasion, the edition. For trophies. */
        RELIC,

        /** A museum label: the name above, the object centred beneath it. */
        PLAQUE,

        /** A file card: no picture, narrow, dashed rules. For something issued. */
        DOSSIER,

        /** Ceremonial: wide, the tags centred on a band of their own. */
        BANNER,

        /** Symmetrical: the object first, its name under it, held between two gems. */
        RUNE,

        /** Understated, everything ranged left, the tags stamped at the bottom right. */
        LEDGER;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "itemsmith.label.theme." + id();
        }

        public String descriptionKey() {
            return "itemsmith.label.theme." + id() + ".desc";
        }

        public static Theme byId(String id) {
            for (Theme theme : values()) {
                if (theme.id().equals(id)) return theme;
            }
            return null;
        }
    }

    private Theme theme = Theme.NONE;

    /**
     * A layout arranged by hand, or null to use the theme's preset.
     *
     * <p>Kept separate from the theme rather than replacing it: the theme is still the thing
     * a staff member picks first, and a custom layout is what they get after moving its rows
     * about. Clearing it is how they go back.</p>
     */
    private PanelLayout layout;

    /**
     * The border this item asks for from whichever tooltip mod draws the window, or null.
     *
     * <p>Held as a plain string because the vocabulary belongs to that mod: Simply Tooltips
     * ships seventeen named borders and can ship more tomorrow. A key nobody recognises is
     * simply ignored, which is what keeps an item shared between two servers from breaking on
     * the one that has a different pack.</p>
     */
    private String hostStyle = "";

    /**
     * Which mod this item wants drawing its tooltip window.
     *
     * <p>A property of the item, not of the client, because it is a design decision and the
     * designs differ: a preset built as a ruled ledger does not survive being handed to a mod
     * that draws ornate frames, and an item meant to look like the rest of the pack should be
     * handed over. {@code AUTO} defers to the server's configured default, which is how an
     * operator sets the house style without anybody editing every item.</p>
     */
    private com.itemsmith.compat.TooltipHost.Preference window =
            com.itemsmith.compat.TooltipHost.Preference.AUTO;

    private boolean showAbilities = true;
    private boolean showOrigin;
    private boolean showEdition = true;
    private boolean showOccasion = true;

    /** Accent used by the themes that colour anything. */
    private int color = 0xD89255;

    /**
     * What the item was made for, when the editor rather than the library says so.
     *
     * <p>A copy minted from the library gets its occasion stamped on the way out. An item
     * edited directly has nobody to inherit one from, so it can be given one here -- and this
     * one wins, because someone typing it is a later decision than the shelf it came off.</p>
     */
    private String occasion = "";

    /** Lines of the staff member's own, shown in whatever style the theme dresses things in. */
    private final java.util.List<String> lines = new java.util.ArrayList<>();

    /** Whether the tooltip's own box is recoloured, not just its text. */
    private boolean frame;

    private int border = 0xD89255;
    private int background = 0xF0100010;

    // -- accessors -----------------------------------------------------------

    public Theme theme() {
        return theme;
    }

    public void theme(Theme value) {
        this.theme = value == null ? Theme.NONE : value;
    }

    public boolean showAbilities() {
        return showAbilities;
    }

    public void showAbilities(boolean value) {
        this.showAbilities = value;
    }

    public boolean showOrigin() {
        return showOrigin;
    }

    public void showOrigin(boolean value) {
        this.showOrigin = value;
    }

    public boolean showEdition() {
        return showEdition;
    }

    public void showEdition(boolean value) {
        this.showEdition = value;
    }

    public boolean showOccasion() {
        return showOccasion;
    }

    public void showOccasion(boolean value) {
        this.showOccasion = value;
    }

    public int color() {
        return color;
    }

    public void color(int value) {
        this.color = value & 0xFFFFFF;
    }

    public String occasion() {
        return occasion;
    }

    public void occasion(String value) {
        this.occasion = value == null ? "" : value.trim();
    }

    /** Mutable, and edited in place by the tab, exactly as the lore list is. */
    public java.util.List<String> lines() {
        return lines;
    }

    public boolean frame() {
        return frame;
    }

    public void frame(boolean value) {
        this.frame = value;
    }

    public int border() {
        return border;
    }

    public void border(int value) {
        this.border = value & 0xFFFFFF;
    }

    /** Kept with its alpha: a tooltip background that is opaque reads as a different window. */
    public int background() {
        return background;
    }

    public void background(int value) {
        this.background = value;
    }

    /** Whether this would add anything at all. */
    public boolean speaks() {
        return theme != Theme.NONE || frame;
    }

    // -- storage -------------------------------------------------------------

    /** The layout this label draws with: its own if it has one, else its theme's preset. */
    public PanelLayout panel() {
        return layout != null ? layout : PanelPresets.of(theme);
    }

    /** Which mod this item asks to draw its window. Never null. */
    public com.itemsmith.compat.TooltipHost.Preference window() {
        return window;
    }

    public void window(com.itemsmith.compat.TooltipHost.Preference value) {
        this.window = value == null ? com.itemsmith.compat.TooltipHost.Preference.AUTO : value;
    }

    /** The border asked of the mod drawing the window, or empty for the preset's choice. */
    public String hostStyle() {
        return hostStyle;
    }

    public void hostStyle(String value) {
        this.hostStyle = value == null ? "" : value;
    }

    /** The hand-arranged layout, or null when the preset is in use. */
    public PanelLayout layout() {
        return layout;
    }

    public void layout(PanelLayout value) {
        this.layout = value;
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("theme", theme.id());
        if (layout != null) tag.put("layout", layout.toTag());
        if (!hostStyle.isEmpty()) tag.putString("host_style", hostStyle);
        if (window != com.itemsmith.compat.TooltipHost.Preference.AUTO) {
            tag.putString("window", window.name().toLowerCase(java.util.Locale.ROOT));
        }
        tag.putBoolean("abilities", showAbilities);
        tag.putBoolean("origin", showOrigin);
        tag.putBoolean("edition", showEdition);
        tag.putBoolean("occasion", showOccasion);
        tag.putInt("color", color);

        // A distinct key: "occasion" already means "is the occasion line shown", and writing
        // a string over that boolean makes the toggle read false ever after.
        if (!occasion.isEmpty()) tag.putString("occasion_text", occasion);
        if (frame) {
            tag.putBoolean("frame", true);
            tag.putInt("border", border);
            tag.putInt("background", background);
        }
        if (!lines.isEmpty()) {
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (String line : lines) list.add(net.minecraft.nbt.StringTag.valueOf(line));
            tag.put("lines", list);
        }
        return tag;
    }

    /** Reads a label back, repairing whatever it finds. */
    public static ItemLabel fromTag(CompoundTag tag) {
        ItemLabel label = new ItemLabel();

        Theme theme = Theme.byId(tag.getString("theme"));
        if (theme != null) label.theme(theme);

        label.showAbilities(!tag.contains("abilities") || tag.getBoolean("abilities"));
        label.showOrigin(tag.getBoolean("origin"));
        label.showEdition(!tag.contains("edition") || tag.getBoolean("edition"));
        label.showOccasion(!tag.contains("occasion") || tag.getBoolean("occasion"));

        if (tag.contains("color")) label.color(tag.getInt("color"));
        if (tag.contains("layout")) label.layout(PanelLayout.fromTag(tag.getCompound("layout")));
        if (tag.contains("host_style")) label.hostStyle(tag.getString("host_style"));
        if (tag.contains("window")) {
            // An unknown name is read as AUTO rather than refused: an item built on a pack
            // with a tooltip mod this one has never heard of must still open.
            try {
                label.window(com.itemsmith.compat.TooltipHost.Preference.valueOf(
                        tag.getString("window").toUpperCase(java.util.Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                label.window(com.itemsmith.compat.TooltipHost.Preference.AUTO);
            }
        }

        label.occasion(tag.getString("occasion_text"));
        label.frame(tag.getBoolean("frame"));
        if (tag.contains("border")) label.border(tag.getInt("border"));
        if (tag.contains("background")) label.background(tag.getInt("background"));

        net.minecraft.nbt.ListTag list =
                tag.getList("lines", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < Math.min(MAX_LINES, list.size()); i++) {
            label.lines().add(list.getString(i));
        }
        return label;
    }

    public ItemLabel copy() {
        return fromTag(toTag());
    }
}
