package com.itemsmith.client.gui.tab;

import com.itemsmith.client.LabelTooltip;
import com.itemsmith.client.gui.EditorScreen;
import com.itemsmith.client.gui.EditorTab;
import com.itemsmith.client.gui.Metrics;
import com.itemsmith.client.gui.Theme;
import com.itemsmith.client.gui.widget.ColorSwatch;
import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.gui.widget.SmithEditBox;
import com.itemsmith.client.gui.widget.SmithToggle;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.permission.PermissionNodes;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.PanelLayout;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Everything about the item's tooltip, in one place.
 *
 * <p>It was spread across two tabs, which is how it grew rather than how it should be used:
 * the preset, the toggles and the text lived beside the aura stage because that tab happened
 * to have a live preview, and the rows lived in a tab of their own because they came last.
 * Choosing a preset and then rearranging its rows is one job, so it is one tab.</p>
 *
 * <p>The left column is what the tooltip says, the right is how it is built, and the preview
 * runs the full width underneath because a panel is up to two hundred and sixty pixels wide
 * and a column cannot hold one.</p>
 *
 * <p>Rows are dragged up and down rather than dropped anywhere, because a tooltip is a column
 * Minecraft stacks and not a canvas it positions. The one entry that cannot be moved is the
 * body: it stands for vanilla's own lines and the label's, and dragging a row past it is how
 * that row moves from the head of the panel to its foot.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class TooltipTab implements EditorTab {

    private static final int FIELD_H = Metrics.FIELD;
    private static final int ROW_H = Metrics.ROW;
    private static final int CAPTION_H = Metrics.CAPTION;
    private static final int GAP = Metrics.GAP;

    private static final int SWATCH = 12;
    private static final int STACK_ROW = 16;
    private static final int CHIP_W = 46;
    private static final int MINI = 16;
    private static final int PREVIEW_H = 120;

    private static final int[] PALETTE = {
            0xD89255, 0xFFFFFF, 0xFF5555, 0xFFAA00, 0xFFFF55,
            0x55FF55, 0x55FFFF, 0x5555FF, 0xAA00AA, 0xFF55FF
    };

    private int leftX;
    private int rightX;
    private int leftWidth;
    private int rightWidth;

    private int themeCaptionY;
    private int themeTop;
    private int linesCaptionY;
    private final int[] lineRowY = new int[4];
    private int textCaptionY;
    private int swatchY;
    private int frameRowY;

    private int stackCaptionY;
    private int listY;
    private int rowCount;
    private int addCaptionY;
    private int windowCaptionY;
    private int hostRowY;
    private int styleRowY;
    private int resetY;
    private int previewCaptionY;

    /**
     * Whether the other mod's model row has been offered to this item yet.
     *
     * <p>Once per editor, not once per layout pass. Seeding on every pass put the row back
     * the instant it was deleted, which made it look nailed down.</p>
     */
    private boolean modelRowSeeded;

    /** The list entry being dragged, in list positions, or -1 when nothing is. */
    private int dragging = -1;

    /** Where it would land, as a gap between entries. */
    private int dropAt;

    /** Built once per frame and shared by the preview and the row list. */
    private ItemStack preview = ItemStack.EMPTY;

    @Override
    public String labelKey() {
        return "itemsmith.ui.tab.tooltip";
    }

    @Override
    public String requiredNode() {
        return PermissionNodes.VISUALS;
    }

    @Override
    public int requiredHeight(EditorState state, int width) {
        int themeRows = (ItemLabel.Theme.values().length + 2) / 3;

        int left = CAPTION_H + themeRows * ROW_H + GAP
                + CAPTION_H + ROW_H * 4 + GAP
                + CAPTION_H + ROW_H * 3 + SWATCH + 4 + ROW_H;

        int rows = panel(state).rows().size() + 1;
        int right = CAPTION_H + rows * (STACK_ROW + 2) + GAP
                + CAPTION_H + 2 * (STACK_ROW + GAP) + GAP
                + CAPTION_H + STACK_ROW + GAP
                + STACK_ROW + GAP
                + (offersBorders(state) ? STACK_ROW + GAP : 0)
                + STACK_ROW;

        return Math.max(left, right) + GAP + CAPTION_H + PREVIEW_H;
    }

    // -- the layout being edited ---------------------------------------------

    private static PanelLayout panel(EditorState state) {
        ItemLabel label = state.label();
        return label == null ? com.itemsmith.visual.PanelPresets.of(ItemLabel.Theme.NONE)
                : label.panel();
    }

    /**
     * Puts the other mod's model row into the stack the first time this tab is opened.
     *
     * <p>Without it there is nothing to drag. The model arrives from Legendary Tooltips
     * already placed, and a row that exists but cannot be seen in the list is a row nobody can
     * move or remove -- which was the complaint. Seeded at the top, because that is where that
     * mod puts it, so seeding changes nothing about how the item looks.</p>
     *
     * <p>Only once, and only where something draws a model. After that the layout is the
     * staff member's: dragging it moves the model, deleting it takes the model away.</p>
     */
    @Override
    public void prepare(EditorState state) {
        seedModelRow(state);
    }

    private void seedModelRow(EditorState state) {
        if (modelRowSeeded) return;
        modelRowSeeded = true;

        if (!com.itemsmith.compat.TooltipHosts.legendaryReady()) return;

        ItemLabel label = state.label();
        if (label == null || !label.panel().decorated()) return;

        PanelLayout current = label.panel();
        boolean already = current.rows().stream()
                .anyMatch(block -> block.kind() == PanelLayout.Kind.MODEL);
        if (already) return;

        List<PanelLayout.Block> rows = new ArrayList<>(current.rows());
        rows.add(0, PanelLayout.Block.model());
        state.labelOrNew().layout(current.withRows(rows, current.bodyIndex() + 1));
    }

    /**
     * Writes a changed layout back.
     *
     * <p>Editing a preset turns it into a layout of the item's own, which is the moment the
     * preset stops deciding how the panel is built. Picking a preset again does not undo
     * that, because it would throw away work without being asked; the button below the rows
     * does.</p>
     */
    private static void apply(EditorScreen screen, EditorState state, PanelLayout changed) {
        state.labelOrNew().layout(changed);
        screen.refreshLayout();
    }

    // -- widgets ---------------------------------------------------------------

    @Override
    public void layout(EditorScreen screen, EditorState state, int x, int y, int width, int height) {
        boolean editable = state.may(PermissionNodes.VISUALS);

        leftWidth = (width - GAP) * 54 / 100;
        rightWidth = width - GAP - leftWidth;
        leftX = x;
        rightX = x + leftWidth + GAP;

        layoutPresets(screen, state, y, editable);
        layoutLines(screen, state, editable);
        layoutText(screen, state, editable);
        layoutStack(screen, state, y, editable);

        previewCaptionY = Math.max(frameRowY + ROW_H, resetY + STACK_ROW) + GAP;
    }

    private void layoutPresets(EditorScreen screen, EditorState state, int top, boolean editable) {
        themeCaptionY = top;
        themeTop = top + CAPTION_H;

        ItemLabel label = state.label();
        int columns = 3;
        int cellW = (leftWidth - (columns - 1) * 3) / columns;

        ItemLabel.Theme[] themes = ItemLabel.Theme.values();
        for (int i = 0; i < themes.length; i++) {
            ItemLabel.Theme theme = themes[i];
            int bx = leftX + (i % columns) * (cellW + 3);
            int by = themeTop + (i / columns) * ROW_H;

            boolean chosen = theme == (label == null ? ItemLabel.Theme.NONE : label.theme());
            Component text = Component.translatable(theme.translationKey());

            SmithButton button = chosen
                    ? SmithButton.accent(bx, by, cellW, FIELD_H, text, () -> {})
                    : SmithButton.neutral(bx, by, cellW, FIELD_H, text, () -> {
                        // The hand-arranged rows go with it. Keeping them meant a preset
                        // button that changed a field nobody could see and left the panel
                        // exactly as it was -- a control that quietly does nothing, which is
                        // worse than one that discards work it can be asked to restore.
                        state.labelOrNew().theme(theme);
                        state.labelOrNew().layout(null);
                        screen.refreshLayout();
                    });
            button.enabled(editable);
            screen.addTabWidget(button);
            screen.addTip(bx, by, cellW, FIELD_H,
                    Component.translatable(theme.descriptionKey()).getString());
        }
    }

    /** Which facts the label is allowed to mention. */
    private void layoutLines(EditorScreen screen, EditorState state, boolean editable) {
        int themeRows = (ItemLabel.Theme.values().length + 2) / 3;
        linesCaptionY = themeTop + themeRows * ROW_H + GAP;

        int y = linesCaptionY + CAPTION_H;
        int toggleX = leftX + Metrics.labelColumn(leftWidth) + 4;
        ItemLabel label = state.label();
        boolean live = editable && label != null && label.speaks();

        lineRowY[0] = y;
        toggle(screen, toggleX, y, live,
                () -> label != null && label.showOccasion(),
                value -> { state.labelOrNew().showOccasion(value); screen.refreshLayout(); });
        y += ROW_H;

        lineRowY[1] = y;
        toggle(screen, toggleX, y, live,
                () -> label != null && label.showEdition(),
                value -> { state.labelOrNew().showEdition(value); screen.refreshLayout(); });
        y += ROW_H;

        lineRowY[2] = y;
        toggle(screen, toggleX, y, live,
                () -> label != null && label.showOrigin(),
                value -> { state.labelOrNew().showOrigin(value); screen.refreshLayout(); });
        y += ROW_H;

        lineRowY[3] = y;
        toggle(screen, toggleX, y, live,
                () -> label == null || label.showAbilities(),
                value -> { state.labelOrNew().showAbilities(value); screen.refreshLayout(); });

        textCaptionY = y + ROW_H + GAP;
    }

    /**
     * The part that makes it an editor rather than a set of switches.
     *
     * <p>An occasion, lines of one's own, an accent, and whether the tooltip's own window is
     * repainted. The toggles above only decide which of the item's existing facts get
     * repeated; this is what somebody types.</p>
     */
    private void layoutText(EditorScreen screen, EditorState state, boolean editable) {
        ItemLabel label = state.label();
        boolean live = editable && label != null && label.speaks();

        int y = textCaptionY + CAPTION_H;

        SmithEditBox occasion = new SmithEditBox(screen.fontRef(), leftX, y, leftWidth, FIELD_H,
                Component.literal(""));
        occasion.setMaxLength(48);
        occasion.setValue(label == null ? "" : label.occasion());
        occasion.setEditable(live);
        occasion.setHint(Component.translatable("itemsmith.label.occasion.hint")
                .withStyle(k -> k.withColor(Theme.TEXT_MUTE)));
        occasion.setResponder(text -> state.labelOrNew().occasion(text));
        screen.addTabWidget(occasion);
        y += ROW_H;

        // Two free lines on screen at a time, and a third appears once the second is used --
        // the same growth the lore editor uses, so a tooltip does not start as a wall of boxes.
        List<String> lines = label == null ? new ArrayList<>() : label.lines();
        int shown = Math.min(ItemLabel.MAX_LINES, lines.size() + 1);

        for (int i = 0; i < Math.min(2, shown); i++) {
            final int index = i;

            SmithEditBox line = new SmithEditBox(screen.fontRef(), leftX, y, leftWidth, FIELD_H,
                    Component.literal(""));
            line.setMaxLength(64);
            line.setValue(index < lines.size() ? lines.get(index) : "");
            line.setEditable(live);
            line.setHint(Component.translatable("itemsmith.label.line.hint")
                    .withStyle(k -> k.withColor(Theme.TEXT_MUTE)));
            line.setResponder(text -> {
                List<String> own = state.labelOrNew().lines();
                while (own.size() <= index) own.add("");
                own.set(index, text);
                while (!own.isEmpty() && own.get(own.size() - 1).isBlank()) {
                    own.remove(own.size() - 1);
                }
            });
            screen.addTabWidget(line);
            y += ROW_H;
        }

        swatchY = y;
        for (int i = 0; i < PALETTE.length; i++) {
            int colour = PALETTE[i];
            int cx = leftX + i * (SWATCH + 2);
            if (cx + SWATCH > leftX + leftWidth) break;

            ColorSwatch swatch = new ColorSwatch(cx, swatchY, SWATCH, colour, picked -> {
                state.labelOrNew().color(picked);
                state.labelOrNew().border(picked);
                screen.refreshLayout();
            });
            swatch.selected(label != null && label.color() == colour);
            swatch.active = live;
            screen.addTabWidget(swatch);
        }

        frameRowY = swatchY + SWATCH + 4;
        SmithToggle frame = new SmithToggle(leftX + Metrics.labelColumn(leftWidth) + 4,
                frameRowY, 24, FIELD_H,
                () -> label != null && label.frame(),
                value -> { state.labelOrNew().frame(value); screen.refreshLayout(); });
        frame.enabled(editable);
        screen.addTabWidget(frame);
    }

    // -- the stack ------------------------------------------------------------

    private void layoutStack(EditorScreen screen, EditorState state, int top, boolean editable) {
        PanelLayout current = panel(state);
        List<PanelLayout.Block> rows = current.rows();
        int body = current.bodyIndex();

        stackCaptionY = top;
        listY = top + CAPTION_H;
        rowCount = rows.size() + 1;

        int slot = 0;
        for (int i = 0; i <= rows.size(); i++) {
            if (i == body) slot++;
            if (i >= rows.size()) break;

            PanelLayout.Block block = rows.get(i);
            int rowY = rowTop(slot);
            int right = rightX + rightWidth;
            final int index = i;

            if (block.hasVariant()) {
                int bx = right - MINI - 2 - CHIP_W;
                screen.addTabWidget(SmithButton.neutral(bx, rowY, CHIP_W, STACK_ROW,
                        Component.literal(block.variantLabel()),
                        () -> replace(screen, state, index, panel(state).rows()
                                .get(index).cycleVariant())).enabled(editable));
                screen.addTip(bx, rowY, CHIP_W, STACK_ROW, translate("itemsmith.ui.layout.variant"));
            }
            if (block.hasAlign()) {
                int bx = right - MINI - 2 - CHIP_W - 2 - MINI;
                screen.addTabWidget(SmithButton.neutral(bx, rowY, MINI, STACK_ROW,
                        Component.literal(alignGlyph(block.align())),
                        () -> replace(screen, state, index, panel(state).rows()
                                .get(index).cycleAlign())).enabled(editable));
                screen.addTip(bx, rowY, MINI, STACK_ROW, translate("itemsmith.ui.layout.align"));
            }

            screen.addTabWidget(SmithButton.danger(right - MINI, rowY, MINI, STACK_ROW,
                    Component.literal("x"), () -> remove(screen, state, index)).enabled(editable));
            screen.addTip(right - MINI, rowY, MINI, STACK_ROW, translate("itemsmith.ui.layout.remove"));

            slot++;
        }

        addCaptionY = listY + rowCount * (STACK_ROW + 2) + GAP;
        int addY = addCaptionY + CAPTION_H;

        // The model row is only offered where something is going to draw one. A button for
        // a row that can never appear is a row somebody spends a minute positioning.
        List<PanelLayout.Kind> offered = new ArrayList<>(List.of(
                PanelLayout.Kind.ICON_NAME, PanelLayout.Kind.NAME, PanelLayout.Kind.ICON,
                PanelLayout.Kind.BADGES, PanelLayout.Kind.RULE, PanelLayout.Kind.GAP,
                PanelLayout.Kind.FOOT));

        if (com.itemsmith.compat.TooltipHosts.legendaryReady()) {
            offered.add(PanelLayout.Kind.MODEL);
        }

        PanelLayout.Kind[] addable = offered.toArray(new PanelLayout.Kind[0]);
        int cellW = (rightWidth - 3 * 2) / 4;

        for (int i = 0; i < addable.length; i++) {
            int bx = rightX + (i % 4) * (cellW + 2);
            int by = addY + (i / 4) * (STACK_ROW + GAP);
            PanelLayout.Kind kind = addable[i];

            screen.addTabWidget(SmithButton.neutral(bx, by, cellW, STACK_ROW,
                    Component.literal(kindLabel(kind)), () -> add(screen, state, kind))
                    .enabled(editable));
        }

        windowCaptionY = addY + 2 * (STACK_ROW + GAP);
        int windowY = windowCaptionY + CAPTION_H;
        int third = (rightWidth - 2 * 2) / 3;

        screen.addTabWidget(SmithButton.neutral(rightX, windowY, third, STACK_ROW,
                Component.literal("< " + current.width()),
                () -> apply(screen, state, current.withWidth(current.width() - 6)))
                .enabled(editable));
        screen.addTabWidget(SmithButton.neutral(rightX + third + 2, windowY, third, STACK_ROW,
                Component.literal(current.width() + " >"),
                () -> apply(screen, state, current.withWidth(current.width() + 6)))
                .enabled(editable));
        screen.addTabWidget(SmithButton.neutral(rightX + 2 * (third + 2), windowY, third, STACK_ROW,
                Component.literal(current.corner().name().toLowerCase(Locale.ROOT)),
                () -> apply(screen, state, current.withCorner(nextCorner(current.corner()))))
                .enabled(editable));
        screen.addTip(rightX, windowY, 2 * third + 2, STACK_ROW,
                translate("itemsmith.ui.layout.width"));

        hostRowY = windowY + STACK_ROW + GAP;
        layoutHost(screen, state, editable);

        resetY = Math.max(hostRowY, styleRowY) + STACK_ROW + GAP;
        boolean custom = state.label() != null && state.label().layout() != null;

        screen.addTabWidget(SmithButton.neutral(rightX, resetY, rightWidth, STACK_ROW,
                Component.translatable("itemsmith.ui.layout.reset"), () -> {
                    if (state.label() != null) state.label().layout(null);
                    screen.refreshLayout();
                }).enabled(editable && custom));
    }

    /**
     * Who draws this item's window, and what to ask them for.
     *
     * <p>Offered rather than stated, which is the whole of the first version's mistake: it
     * chose once per client, handed every Itemsmith item to whichever tooltip mod the pack
     * had, and so quietly made the preset editor above it decide nothing at all. The choice
     * belongs to the item, because it is a design decision -- a ledger preset and an ornate
     * animated frame are two different intentions and both are wanted, on different items.</p>
     *
     * <p>Only the mods actually installed are offered. A button for a mod that is not there
     * is a setting that does nothing, which is the same failure in a smaller shape.</p>
     */
    private void layoutHost(EditorScreen screen, EditorState state, boolean editable) {
        List<com.itemsmith.compat.TooltipHost.Preference> offered = new ArrayList<>();
        offered.add(com.itemsmith.compat.TooltipHost.Preference.ITEMSMITH);
        if (com.itemsmith.compat.TooltipHosts.simplyReady()) {
            offered.add(com.itemsmith.compat.TooltipHost.Preference.SIMPLY_TOOLTIPS);
        }
        if (com.itemsmith.compat.TooltipHosts.legendaryReady()) {
            offered.add(com.itemsmith.compat.TooltipHost.Preference.LEGENDARY_TOOLTIPS);
        }

        // With nothing else installed there is nothing to choose between, and a lone button
        // that is always pressed is noise.
        if (offered.size() > 1) layoutHostButtons(screen, state, offered, editable);

        styleRowY = hostRowY + (offered.size() > 1 ? STACK_ROW + GAP : 0);
        if (offersBorders(state)) layoutBorderStyle(screen, state, editable);
    }

    private void layoutHostButtons(EditorScreen screen, EditorState state,
                                   List<com.itemsmith.compat.TooltipHost.Preference> offered,
                                   boolean editable) {
        com.itemsmith.compat.TooltipHost current =
                com.itemsmith.compat.TooltipHosts.hostFor(state.label());

        int cellW = (rightWidth - (offered.size() - 1) * 2) / offered.size();
        for (int i = 0; i < offered.size(); i++) {
            com.itemsmith.compat.TooltipHost.Preference choice = offered.get(i);
            int bx = rightX + i * (cellW + 2);

            boolean chosen = current.name().equals(choice.name());
            Component text = Component.translatable(hostKey(choice));

            SmithButton button = chosen
                    ? SmithButton.accent(bx, hostRowY, cellW, STACK_ROW, text, () -> {})
                    : SmithButton.neutral(bx, hostRowY, cellW, STACK_ROW, text, () -> {
                        state.labelOrNew().window(choice);
                        screen.refreshLayout();
                    });
            screen.addTabWidget(button.enabled(editable));
            screen.addTip(bx, hostRowY, cellW, STACK_ROW, translate(hostTipKey(choice)));
        }
    }

    /** Whether this item is handed to a mod whose borders it can name. */
    private static boolean offersBorders(EditorState state) {
        return com.itemsmith.compat.TooltipHosts.hostFor(state.label())
                        == com.itemsmith.compat.TooltipHost.SIMPLY_TOOLTIPS
                && !com.itemsmith.compat.simplytooltips.SimplyTooltipsBridge
                        .availableStyles().isEmpty();
    }

    /** Which of that mod's borders this item asks for, cycled one at a time. */
    private void layoutBorderStyle(EditorScreen screen, EditorState state, boolean editable) {
        List<String> styles = new ArrayList<>();
        styles.add("");
        styles.addAll(com.itemsmith.compat.simplytooltips.SimplyTooltipsBridge.availableStyles());

        ItemLabel label = state.label();
        String chosen = label == null ? "" : label.hostStyle();

        int at = Math.max(0, styles.indexOf(chosen));
        String next = styles.get((at + 1) % styles.size());

        Component text = chosen.isEmpty()
                ? Component.translatable("itemsmith.ui.layout.border_default")
                : Component.literal(chosen.toLowerCase(Locale.ROOT));

        screen.addTabWidget(SmithButton.neutral(rightX, styleRowY, rightWidth, STACK_ROW, text,
                () -> {
                    state.labelOrNew().hostStyle(next);
                    screen.refreshLayout();
                }).enabled(editable));
        screen.addTip(rightX, styleRowY, rightWidth, STACK_ROW,
                translate("itemsmith.ui.layout.border.tip"));
    }

    private void toggle(EditorScreen screen, int x, int y, boolean editable,
                        java.util.function.BooleanSupplier value,
                        java.util.function.Consumer<Boolean> onToggle) {
        SmithToggle widget = new SmithToggle(x, y, 24, FIELD_H, value, onToggle);
        widget.enabled(editable);
        screen.addTabWidget(widget);
    }

    // -- the edits -------------------------------------------------------------

    private void replace(EditorScreen screen, EditorState state, int index, PanelLayout.Block block) {
        PanelLayout current = panel(state);
        List<PanelLayout.Block> rows = new ArrayList<>(current.rows());
        if (index < 0 || index >= rows.size()) return;

        rows.set(index, block);
        apply(screen, state, current.withRows(rows, current.bodyIndex()));
    }

    private void remove(EditorScreen screen, EditorState state, int index) {
        PanelLayout current = panel(state);
        List<PanelLayout.Block> rows = new ArrayList<>(current.rows());
        if (index < 0 || index >= rows.size()) return;

        rows.remove(index);
        // A row removed from above the body takes the body up with it.
        int body = current.bodyIndex() - (index < current.bodyIndex() ? 1 : 0);
        apply(screen, state, current.withRows(rows, body));
    }

    private void add(EditorScreen screen, EditorState state, PanelLayout.Kind kind) {
        PanelLayout current = panel(state);
        List<PanelLayout.Block> rows = new ArrayList<>(current.rows());
        if (rows.size() >= PanelLayout.MAX_ROWS) return;

        // New rows join the head, which is where all but one of the presets put theirs, and
        // are dragged past the body if they were wanted at the foot.
        rows.add(current.bodyIndex(), blank(kind));
        apply(screen, state, current.withRows(rows, current.bodyIndex() + 1));
    }

    private static PanelLayout.Block blank(PanelLayout.Kind kind) {
        return switch (kind) {
            case ICON_NAME -> PanelLayout.Block.iconName(PanelLayout.Frame.BRACKET, PanelLayout.Align.LEFT);
            case ICON -> PanelLayout.Block.icon(PanelLayout.Frame.DIAMOND, PanelLayout.Align.CENTRE);
            case NAME -> PanelLayout.Block.name(PanelLayout.Align.LEFT);
            case BADGES -> PanelLayout.Block.badges(PanelLayout.Align.LEFT);
            case RULE -> PanelLayout.Block.rule(PanelLayout.Rule.THIN);
            case GAP -> PanelLayout.Block.gap(3);
            case FOOT -> PanelLayout.Block.foot();
            case MODEL -> PanelLayout.Block.model();
        };
    }

    private static PanelLayout.Corner nextCorner(PanelLayout.Corner corner) {
        PanelLayout.Corner[] values = PanelLayout.Corner.values();
        return values[(corner.ordinal() + 1) % values.length];
    }

    // -- dragging ---------------------------------------------------------------

    /**
     * The list as the gesture sees it: every row, with a null standing in for the body.
     *
     * <p>Having the body occupy a place of its own is what makes a move one operation instead
     * of two. Where it ends up afterwards is read back out of the list rather than tracked
     * through the move.</p>
     */
    private static List<PanelLayout.Block> entries(PanelLayout layout) {
        List<PanelLayout.Block> entries = new ArrayList<>(layout.prologue());
        entries.add(null);
        entries.addAll(layout.epilogue());
        return entries;
    }

    @Override
    public boolean tabMouseClicked(EditorScreen screen, EditorState state,
                                   double mouseX, double mouseY, int button) {
        if (button != 0 || !state.may(PermissionNodes.VISUALS)) return false;

        int entry = entryAt(mouseY);
        if (entry < 0) return false;

        // The body is not ours to move, and the grip is the left edge of a line: the rest of
        // it carries the controls, and a drag that could start anywhere would fight them.
        if (entry == panel(state).bodyIndex()) return false;
        if (mouseX < rightX || mouseX > rightX + 20) return false;

        dragging = entry;
        dropAt = entry;
        return true;
    }

    @Override
    public boolean tabMouseDragged(EditorScreen screen, EditorState state,
                                   double mouseX, double mouseY, int button) {
        if (dragging < 0) return false;

        dropAt = gapAt(mouseY);
        return true;
    }

    @Override
    public boolean tabMouseReleased(EditorScreen screen, EditorState state,
                                    double mouseX, double mouseY, int button) {
        if (dragging < 0) return false;

        PanelLayout current = panel(state);
        List<PanelLayout.Block> entries = entries(current);
        int from = dragging;
        dragging = -1;

        if (from < 0 || from >= entries.size()) return true;

        PanelLayout.Block moved = entries.remove(from);
        // The gap the pointer is nearest counts entries before the removal, so a move down
        // the list lands one place late without this.
        int to = Math.max(0, Math.min(entries.size(), dropAt > from ? dropAt - 1 : dropAt));
        entries.add(to, moved);

        List<PanelLayout.Block> rows = new ArrayList<>();
        int body = 0;
        for (PanelLayout.Block entry : entries) {
            if (entry == null) {
                body = rows.size();
            } else {
                rows.add(entry);
            }
        }
        apply(screen, state, current.withRows(rows, body));
        return true;
    }

    /** The list entry under a y, or -1 when the pointer is not on one. */
    private int entryAt(double mouseY) {
        for (int entry = 0; entry < rowCount; entry++) {
            int top = rowTop(entry);
            if (mouseY >= top && mouseY <= top + STACK_ROW) return entry;
        }
        return -1;
    }

    /** Which gap between entries the pointer is nearest, for dropping into. */
    private int gapAt(double mouseY) {
        int gap = (int) Math.round((mouseY - listY) / (double) (STACK_ROW + 2));
        return Math.max(0, Math.min(rowCount, gap));
    }

    private int rowTop(int entry) {
        return listY + entry * (STACK_ROW + 2);
    }

    // -- drawing -----------------------------------------------------------------

    @Override
    public void renderContent(GuiGraphics g, Font font, EditorState state, int mouseX, int mouseY) {
        preview = state.toStack();

        Theme.section(g, font, translate("itemsmith.label.theme"), leftX, themeCaptionY, leftWidth);
        Theme.section(g, font, translate("itemsmith.label.lines"), leftX, linesCaptionY, leftWidth);

        label(g, font, "itemsmith.label.occasion", lineRowY[0]);
        label(g, font, "itemsmith.label.edition", lineRowY[1]);
        label(g, font, "itemsmith.label.origin", lineRowY[2]);
        label(g, font, "itemsmith.label.abilities", lineRowY[3]);

        Theme.section(g, font, translate("itemsmith.label.text"), leftX, textCaptionY, leftWidth);
        label(g, font, "itemsmith.label.window", frameRowY);

        renderStack(g, font, state);
        renderPreview(g, font, state);
    }

    private void renderStack(GuiGraphics g, Font font, EditorState state) {
        PanelLayout current = panel(state);
        List<PanelLayout.Block> rows = current.rows();
        int body = current.bodyIndex();

        Theme.section(g, font, translate("itemsmith.ui.layout.stack"), rightX, stackCaptionY,
                rightWidth);

        int slot = 0;
        for (int i = 0; i <= rows.size(); i++) {
            if (i == body) {
                drawBody(g, font, rowTop(slot));
                slot++;
            }
            if (i >= rows.size()) break;
            drawRow(g, font, rows.get(i), rowTop(slot), slot == dragging);
            slot++;
        }

        if (dragging >= 0) {
            // The line the row would land on, drawn where the drop will actually put it.
            int y = rowTop(Math.max(0, Math.min(rowCount, dropAt))) - 1;
            g.fill(rightX, y, rightX + rightWidth, y + 1, Theme.ACCENT_HI);
        }

        Theme.section(g, font, translate("itemsmith.ui.layout.add"), rightX, addCaptionY, rightWidth);
        Theme.section(g, font, translate("itemsmith.ui.layout.window"), rightX, windowCaptionY,
                rightWidth);
    }

    /** What to call whoever is drawing, in the player's own language. */
    private static String hostKey(com.itemsmith.compat.TooltipHost.Preference choice) {
        return switch (choice) {
            case SIMPLY_TOOLTIPS -> "itemsmith.ui.layout.host.simply";
            case LEGENDARY_TOOLTIPS -> "itemsmith.ui.layout.host.legendary";
            default -> "itemsmith.ui.layout.host.itemsmith";
        };
    }

    private static String hostTipKey(com.itemsmith.compat.TooltipHost.Preference choice) {
        return hostKey(choice) + ".tip";
    }

    private void drawRow(GuiGraphics g, Font font, PanelLayout.Block block, int y, boolean lifted) {
        Theme.panel(g, rightX, y, rightWidth, STACK_ROW, lifted ? Theme.BG_3 : Theme.BG_1, Theme.LINE);

        // The grip, which is also the only part of the row a drag may start on.
        for (int i = 0; i < 3; i++) {
            g.fill(rightX + 5, y + 4 + i * 3, rightX + 12, y + 5 + i * 3, Theme.TEXT_MUTE);
        }
        g.drawString(font, fit(font, kindLabel(block.kind()), rightWidth - 90),
                rightX + 18, y + 4, Theme.TEXT, true);
    }

    private void drawBody(GuiGraphics g, Font font, int y) {
        // Not a row of ours: it stands for everything the panel does not own, and it is drawn
        // differently so that nobody tries to drag or delete it.
        Theme.panel(g, rightX, y, rightWidth, STACK_ROW, Theme.BG_0, Theme.LINE_STRONG);
        g.drawString(font, fit(font, translate("itemsmith.ui.layout.body"), rightWidth - 24),
                rightX + 18, y + 4, Theme.TEXT_DIM, true);
    }

    /**
     * The tooltip as it will appear, drawn by the game rather than imitated.
     *
     * <p>The head, the rules, the tags and the wrapping are all produced while the game
     * assembles a tooltip, so anything drawn by hand here would be a picture of a window that
     * exists nowhere. Rendering the real stack through the real pipeline costs a few more draw
     * calls and can never drift.</p>
     */
    private void renderPreview(GuiGraphics g, Font font, EditorState state) {
        Theme.section(g, font, translate("itemsmith.preview.tooltip"), leftX, previewCaptionY,
                leftWidth + GAP + rightWidth);

        int y = previewCaptionY + CAPTION_H;
        if (preview.isEmpty()) return;

        if (LabelTooltip.lines(preview, state.label()).isEmpty()) {
            // Worth saying: an unthemed item looks exactly like any other, and without this
            // the panel reads as broken rather than as switched off.
            g.drawString(font, translate("itemsmith.preview.no_label"), leftX, y,
                    Theme.TEXT_MUTE, true);
            y += CAPTION_H;
        }

        // The positioner offsets by (+12, -12) from the point it is given, so the anchor is
        // walked back by the same amount to land the window where the section wants it.
        g.renderTooltip(font, preview, leftX - 12, y + 12);
    }

    // -- words --------------------------------------------------------------------

    private void label(GuiGraphics g, Font font, String key, int y) {
        g.drawString(font, translate(key), leftX, y + 3, Theme.TEXT_DIM, true);
    }

    private static String kindLabel(PanelLayout.Kind kind) {
        return translate("itemsmith.ui.layout.kind." + kind.name().toLowerCase(Locale.ROOT));
    }

    private static String alignGlyph(PanelLayout.Align align) {
        return switch (align) {
            case LEFT -> "<";
            case CENTRE -> "=";
            case RIGHT -> ">";
        };
    }

    private static String fit(Font font, String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, Math.max(8, width - 6)) + "...";
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
