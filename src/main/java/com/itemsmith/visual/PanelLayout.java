package com.itemsmith.visual;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A tooltip panel described as an ordered stack of rows.
 *
 * <p>This exists because a tooltip is not a canvas. Minecraft builds one by asking each
 * component for its height and stacking them, so there is no coordinate at which to drop an
 * element: what varies between two designs is which rows appear, in what order, and how each
 * is aligned across the width. Describing a panel that way instead of hard-coding one method
 * per theme is what lets a preset be a value, and what lets the editor hand someone a way to
 * rearrange it.</p>
 *
 * <p>A layout is split around the body because the body is the part nobody owns: vanilla's
 * own lines, whatever the label says, and whatever other mods added. The prologue goes above
 * it and the epilogue below, and nothing in between is ever touched.</p>
 *
 * <p>It lives on the common side rather than with the renderer because a custom layout is
 * stored on the item and has to survive the trip: written by one client, validated by the
 * server, read by every other client that sees the item.</p>
 */
public record PanelLayout(int width, float tint, Corner corner,
                          List<Block> prologue, List<Block> epilogue) {

    /** What marks the four corners of the window itself. */
    public enum Corner { NONE, BRACKET, NOTCH, FLOURISH, PIN }

    /** Where a row sits across the panel's width. */
    public enum Align { LEFT, CENTRE, RIGHT }

    /** What a divider looks like. */
    public enum Rule { THIN, TICKED, GEM, DOUBLE, DASHED, CHEVRON }

    /** What the item's picture sits in. */
    public enum Frame { NONE, BRACKET, DIAMOND, PLATE, RUNIC }

    /**
     * What a row of the stack is.
     *
     * <p>A row that shows a picture shows whichever picture the window's owner draws: the item
     * as Itemsmith renders it, or the turning model of the mod the item was handed to. There
     * is no separate row for the second, because two head rows competing over one name is
     * what every arrangement of them turned into.</p>
     */
    public enum Kind { ICON_NAME, NAME, ICON, BADGES, RULE, GAP, FOOT }

    // A layout arrives from another client's editor, so every bound is enforced on read
    // rather than trusted. A panel six hundred pixels wide is a panel that covers the screen
    // of everybody who happens to look at the item.
    public static final int MIN_WIDTH = 120;
    public static final int MAX_WIDTH = 260;
    public static final int MAX_ROWS = 14;
    public static final float MAX_TINT = 0.35F;

    public PanelLayout {
        prologue = prologue == null ? List.of() : List.copyOf(prologue);
        epilogue = epilogue == null ? List.of() : List.copyOf(epilogue);
    }

    /**
     * One row of the stack.
     *
     * <p>Fields that do not apply to a kind are left null rather than split across seven
     * record types; the factories are the intended way in, and they only set what matters.</p>
     */
    public record Block(Kind kind, Align align, Rule rule, Frame frame, int size) {

        public Block {
            align = align == null ? Align.LEFT : align;
        }

        public static Block iconName(Frame frame, Align align) {
            return new Block(Kind.ICON_NAME, align, null, frame, 0);
        }

        public static Block icon(Frame frame, Align align) {
            return new Block(Kind.ICON, align, null, frame, 0);
        }

        public static Block name(Align align) {
            return new Block(Kind.NAME, align, null, null, 0);
        }

        /**
         * A name row that begins past something drawn to its left.
         *
         * <p>{@code size} is the indent, which a plain name row has no use for. It exists for
         * the one case that needs it: the turning item model another mod contributes asks the
         * layout for four pixels and draws twenty-two, so the name set beside it has to start
         * clear of it and stand tall enough to cover what it does not declare.</p>
         */
        public static Block nameBeside(int indent) {
            return new Block(Kind.NAME, Align.LEFT, null, null, Math.max(0, indent));
        }

        public static Block badges(Align align) {
            return new Block(Kind.BADGES, align, null, null, 0);
        }

        public static Block rule(Rule rule) {
            return new Block(Kind.RULE, Align.LEFT, rule, null, 0);
        }

        public static Block gap(int pixels) {
            return new Block(Kind.GAP, Align.LEFT, null, null, Math.max(1, Math.min(12, pixels)));
        }

        public static Block foot() {
            return new Block(Kind.FOOT, Align.LEFT, null, null, 0);
        }

        /** A row of the same kind with its own option advanced by one. */
        public Block cycleVariant() {
            return switch (kind) {
                case RULE -> new Block(kind, align, next(Rule.values(), rule), frame, size);
                case ICON, ICON_NAME -> new Block(kind, align, rule, next(Frame.values(), frame), size);
                case GAP -> gap(size >= 12 ? 1 : size + 1);
                default -> this;
            };
        }

        /** A row of the same kind ranged one step further across the panel. */
        public Block cycleAlign() {
            return switch (kind) {
                case RULE, GAP, FOOT -> this;
                default -> new Block(kind, next(Align.values(), align), rule, frame, size);
            };
        }

        /** Whether this kind has a variant worth cycling, for the editor's chip. */
        public boolean hasVariant() {
            return kind == Kind.RULE || kind == Kind.ICON || kind == Kind.ICON_NAME
                    || kind == Kind.GAP;
        }

        public boolean hasAlign() {
            return kind != Kind.RULE && kind != Kind.GAP && kind != Kind.FOOT;
        }

        /** What the editor shows on the variant chip. */
        public String variantLabel() {
            return switch (kind) {
                case RULE -> rule == null ? "-" : rule.name().toLowerCase(Locale.ROOT);
                case ICON, ICON_NAME -> frame == null ? "-" : frame.name().toLowerCase(Locale.ROOT);
                case GAP -> String.valueOf(size);
                default -> "";
            };
        }

        private static <T extends Enum<T>> T next(T[] values, T current) {
            int index = current == null ? 0 : (current.ordinal() + 1) % values.length;
            return values[index];
        }

        CompoundTag toTag() {
            CompoundTag tag = new CompoundTag();
            tag.putString("k", kind.name());
            tag.putString("a", align.name());
            if (rule != null) tag.putString("r", rule.name());
            if (frame != null) tag.putString("f", frame.name());
            if (size > 0) tag.putInt("s", size);
            return tag;
        }

        static Block fromTag(CompoundTag tag) {
            // A row kind that briefly existed on its own. An item saved with one is read as
            // the head row it has since been folded into, so nothing built while it existed
            // comes back short a row.
            if ("MODEL".equals(tag.getString("k"))) return iconName(Frame.BRACKET, Align.LEFT);

            Kind kind = read(Kind.values(), tag.getString("k"));
            if (kind == null) return null;

            return new Block(kind,
                    read(Align.values(), tag.getString("a")),
                    read(Rule.values(), tag.getString("r")),
                    read(Frame.values(), tag.getString("f")),
                    Math.max(0, Math.min(12, tag.getInt("s"))));
        }

        private static <T extends Enum<T>> T read(T[] values, String name) {
            if (name == null || name.isEmpty()) return null;
            for (T value : values) {
                if (value.name().equals(name)) return value;
            }
            return null;
        }
    }

    // -- the editor's view: one list and a split point -------------------------

    /** Every row, prologue then epilogue, as the editor drags them about. */
    public List<Block> rows() {
        List<Block> rows = new ArrayList<>(prologue);
        rows.addAll(epilogue);
        return rows;
    }

    /** Where the body sits in {@link #rows()}. */
    public int bodyIndex() {
        return prologue.size();
    }

    /** The same panel with its rows replaced, split at {@code bodyIndex}. */
    public PanelLayout withRows(List<Block> rows, int bodyIndex) {
        List<Block> capped = rows.size() > MAX_ROWS ? rows.subList(0, MAX_ROWS) : rows;
        int split = Math.max(0, Math.min(capped.size(), bodyIndex));
        return new PanelLayout(width, tint, corner,
                List.copyOf(capped.subList(0, split)),
                List.copyOf(capped.subList(split, capped.size())));
    }

    public PanelLayout withWidth(int value) {
        return new PanelLayout(clampWidth(value), tint, corner, prologue, epilogue);
    }

    public PanelLayout withCorner(Corner value) {
        return new PanelLayout(width, tint, value, prologue, epilogue);
    }

    public PanelLayout withTint(float value) {
        return new PanelLayout(width, clampTint(value), corner, prologue, epilogue);
    }

    // -- questions the renderer and the lines ask -------------------------------

    /** True when this layout draws anything at all. */
    public boolean decorated() {
        return width > 0;
    }

    /**
     * True when a row of this layout shows the tags.
     *
     * <p>Asked by the body lines, so that a fact already on show as a tag is not printed
     * again underneath it.</p>
     */
    public boolean hasBadges() {
        return contains(Kind.BADGES);
    }

    /** True when a row redraws the item's name, so the vanilla name line can be dropped. */
    public boolean namesItem() {
        return contains(Kind.ICON_NAME) || contains(Kind.NAME);
    }

    private boolean contains(Kind kind) {
        for (Block block : prologue) {
            if (block.kind() == kind) return true;
        }
        for (Block block : epilogue) {
            if (block.kind() == kind) return true;
        }
        return false;
    }

    // -- colours ---------------------------------------------------------------

    /**
     * The window's own ground, tinted from the item's accent.
     *
     * <p>This is what stops a tooltip reading as vanilla. Ornaments drawn inside Minecraft's
     * purple box still look like Minecraft's box with ornaments in it; the ground is noticed
     * before anything drawn on it. Tinting rather than fixing the colour means a blue item
     * gets a navy panel and a gold one a warm brown, from one rule.</p>
     */
    public int background(int accent) {
        int r = (int) (((accent >> 16) & 0xFF) * tint);
        int g = (int) (((accent >> 8) & 0xFF) * tint);
        int b = (int) ((accent & 0xFF) * tint);
        // Vanilla's own ground is 0xF0 alpha; matching it keeps the world readable behind.
        return 0xF0000000 | (r << 16) | (g << 8) | b;
    }

    /**
     * The bottom of the background, which fades away from the top.
     *
     * <p>Here rather than in each of the three places that paint a window, which is where it
     * used to be, in three copies that had already begun to disagree.</p>
     */
    public int backgroundEnd(int accent) {
        int top = background(accent);
        int r = (((top >> 16) & 0xFF) * 3) / 4;
        int g = (((top >> 8) & 0xFF) * 3) / 4;
        int b = ((top & 0xFF) * 3) / 4;
        return (top & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /**
     * The accent, lifted until the title can be read on this panel's own ground.
     *
     * <p>The same colour paints both: the title at full strength and the background at a
     * fraction of it. That is what makes a panel look like one thing, and it is also why a
     * dark accent produced a name in near-black on near-black. Nothing refused the colour and
     * nothing warned about it -- the tooltip simply came out with an unreadable title.</p>
     *
     * <p>So the title is lifted toward white until it clears a contrast ratio, and a pale
     * accent is left exactly as chosen. The ratio is the one the web has settled on for large
     * text; a tooltip title is large text by any measure.</p>
     */
    public int titleColour(int accent) {
        int ground = background(accent);
        int lifted = accent;

        for (int step = 0; step < LIFT_STEPS && contrast(lifted, ground) < MIN_CONTRAST; step++) {
            lifted = lift(lifted);
        }
        return 0xFF000000 | lifted;
    }

    /** What the web asks of large text, which a tooltip's title is by any measure. */
    private static final float MIN_CONTRAST = 3.0F;

    /** Enough steps to reach white from black; the loop stops as soon as it has cleared. */
    private static final int LIFT_STEPS = 24;

    /** One step of the accent toward white, the same step the panels use for their highlights. */
    private static int lift(int rgb) {
        int r = ((rgb >> 16) & 0xFF) + (255 - ((rgb >> 16) & 0xFF)) / 8 + 1;
        int g = ((rgb >> 8) & 0xFF) + (255 - ((rgb >> 8) & 0xFF)) / 8 + 1;
        int b = (rgb & 0xFF) + (255 - (rgb & 0xFF)) / 8 + 1;
        return (Math.min(255, r) << 16) | (Math.min(255, g) << 8) | Math.min(255, b);
    }

    /** The ratio between two colours' relative luminance, as the web defines it. */
    private static float contrast(int first, int second) {
        float a = luminance(first);
        float b = luminance(second);
        return (Math.max(a, b) + 0.05F) / (Math.min(a, b) + 0.05F);
    }

    private static float luminance(int rgb) {
        return 0.2126F * channel((rgb >> 16) & 0xFF)
                + 0.7152F * channel((rgb >> 8) & 0xFF)
                + 0.0722F * channel(rgb & 0xFF);
    }

    private static float channel(int value) {
        float v = value / 255.0F;
        return v <= 0.03928F ? v / 12.92F : (float) Math.pow((v + 0.055F) / 1.055F, 2.4F);
    }

    public int borderStart(int accent) {
        return 0xFF000000 | accent;
    }

    /** The dark end of the border gradient, which is what gives the edge its depth. */
    public int borderEnd(int accent) {
        int r = (int) (((accent >> 16) & 0xFF) * 0.35F);
        int g = (int) (((accent >> 8) & 0xFF) * 0.35F);
        int b = (int) ((accent & 0xFF) * 0.35F);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // -- storage ---------------------------------------------------------------

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("w", width);
        tag.putFloat("t", tint);
        tag.putString("c", corner.name());
        tag.put("p", list(prologue));
        tag.put("e", list(epilogue));
        return tag;
    }

    private static ListTag list(List<Block> blocks) {
        ListTag out = new ListTag();
        for (Block block : blocks) out.add(block.toTag());
        return out;
    }

    /**
     * Reads a layout, clamped.
     *
     * <p>Every bound is applied here because this is the door: the tag came off an item that
     * somebody else's client wrote, and a width or a row count taken on trust is a tooltip
     * that covers the screen of whoever looks at it.</p>
     */
    public static PanelLayout fromTag(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) return null;

        List<Block> prologue = blocks(tag, "p");
        List<Block> epilogue = blocks(tag, "e");
        int total = prologue.size() + epilogue.size();
        if (total > MAX_ROWS) {
            epilogue = epilogue.subList(0, Math.max(0, MAX_ROWS - prologue.size()));
            if (prologue.size() > MAX_ROWS) prologue = prologue.subList(0, MAX_ROWS);
        }

        Corner corner = Block.read(Corner.values(), tag.getString("c"));
        return new PanelLayout(clampWidth(tag.getInt("w")), clampTint(tag.getFloat("t")),
                corner == null ? Corner.NONE : corner, prologue, epilogue);
    }

    private static List<Block> blocks(CompoundTag tag, String key) {
        List<Block> blocks = new ArrayList<>();
        ListTag list = tag.getList(key, Tag.TAG_COMPOUND);

        for (int i = 0; i < list.size(); i++) {
            Block block = Block.fromTag(list.getCompound(i));
            if (block != null) blocks.add(block);
        }
        return blocks;
    }

    private static int clampWidth(int value) {
        return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, value));
    }

    private static float clampTint(float value) {
        return Math.max(0F, Math.min(MAX_TINT, value));
    }
}
