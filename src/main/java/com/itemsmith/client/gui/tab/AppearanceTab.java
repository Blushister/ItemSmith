package com.itemsmith.client.gui.tab;

import com.itemsmith.client.color.ColorPicker;
import com.itemsmith.client.color.GradientBuilder;
import com.itemsmith.client.gui.Columns;
import com.itemsmith.client.gui.EditorScreen;
import com.itemsmith.client.gui.EditorTab;
import com.itemsmith.client.gui.Metrics;
import com.itemsmith.client.gui.Theme;
import com.itemsmith.client.gui.widget.ChannelSlider;
import com.itemsmith.client.gui.widget.ColorChip;
import com.itemsmith.client.gui.widget.ColorSwatch;
import com.itemsmith.client.gui.widget.SkinCell;
import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.gui.widget.SmithEditBox;
import com.itemsmith.client.gui.widget.SmithToggle;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.permission.PermissionNodes;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * Appearance: the item's words on the left, the colour workshop on the right.
 *
 * <p>The workshop edits one field at a time. Every colourable field carries a chip showing
 * its own stops; clicking a chip aims the palette, the channels and the gradient at that
 * field. One workshop pointed at a selection beats three duplicated pickers, and it is the
 * only arrangement that scales to a lore list of arbitrary length.</p>
 *
 * <p>Both panes run strictly top to bottom and the tab reports the height it needs, which
 * the screen scrolls. Nothing is pinned to a bottom edge -- pinning is what makes two blocks
 * meet in the middle when the window is shorter than the layout assumed.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class AppearanceTab implements EditorTab {

    private static final int FIELD_H = Metrics.FIELD;
    private static final int ROW_H = Metrics.ROW;
    private static final int MINI = Metrics.MINI;
    private static final int CHIP_W = 10;
    private static final int SWATCH = 14;
    private static final int SWATCHES_PER_ROW = 8;
    private static final int CAPTION_H = Metrics.CAPTION;
    private static final int GAP = Metrics.GAP;

    /** Which field the colour workshop currently edits. */
    private enum TargetKind { NAME, ITEM_NAME, LORE }

    private TargetKind targetKind = TargetKind.NAME;
    private int targetLore = -1;

    private final ColorPicker picker = new ColorPicker();
    private final String[] gradientHex = {"#FFF200", "#FF7A00", "#D41C1C"};

    private SmithEditBox hexBox;
    private ChannelSlider redSlider;
    private ChannelSlider greenSlider;
    private ChannelSlider blueSlider;
    private final List<ColorSwatch> swatches = new ArrayList<>();
    private boolean syncing;

    // Geometry captured during layout so renderContent can draw captions in place.
    private int leftX;
    private int rightX;
    private int paneTop;
    private int leftBottom;
    private int rightBottom;
    private int leftWidth;
    private int rightWidth;
    private int labelWidth;
    private int nameCaptionY;
    private int baseNameCaptionY;
    private int loreCaptionY;
    private int displayCaptionY;
    private int colourCaptionY;
    private int gradientCaptionY;
    private int skinCaptionY;

    /** Skins per row in the picker, plus one cell for "the item's own shape". */
    private static final int SKIN_CELL = 30;
    private static final int SKIN_GAP = 3;
    /** Past this many shapes, finding one by eye wants a filter. */
    private static final int SKIN_SEARCH_FROM = 24;
    private String skinFilter = "";
    private int rarityRowY;
    private int glintRowY;
    private int dyeRowY;
    private int modelRowY;
    private int emptyLoreY = -1;

    @Override
    public Center center() {
        return Center.ITEM;
    }

    @Override
    public String labelKey() {
        return "itemsmith.ui.tab.appearance";
    }

    @Override
    public String requiredNode() {
        return PermissionNodes.APPEARANCE;
    }

    @Override
    public int requiredHeight(EditorState state, int width) {
        int loreRows = Math.max(1, state.lore().size());

        int left = CAPTION_H + FIELD_H + GAP
                + CAPTION_H + FIELD_H + GAP
                + CAPTION_H + loreRows * ROW_H + FIELD_H + GAP + 2
                + CAPTION_H + ROW_H * 4;

        int right = CAPTION_H + (SWATCH + 2) * 2 + 4
                + (FIELD_H + 3) * 3 + 1
                + FIELD_H + GAP + 2
                + CAPTION_H + FIELD_H + 4 + FIELD_H
                + GAP + skinsHeight(Columns.of(0, width, 55).rightWidth());

        return Math.max(left, right);
    }

    @Override
    public void layout(EditorScreen screen, EditorState state, int x, int y, int width, int height) {
        boolean editable = state.may(PermissionNodes.APPEARANCE);

        Columns columns = Columns.of(x, width, 55);
        leftWidth = columns.leftWidth();
        rightWidth = columns.rightWidth();
        leftX = columns.leftX();
        rightX = columns.rightX();
        // Between the item and the edge the labels need more room than their fields.
        labelWidth = Columns.wide(width) ? Math.min(100, leftWidth - 56)
                : Metrics.labelColumn(leftWidth);

        paneTop = y;
        clampTarget(state);
        layoutTextPane(screen, state, y, editable);
        layoutColourPane(screen, state, y, editable);
    }

    // -- left pane: what the item says ---------------------------------------

    private void layoutTextPane(EditorScreen screen, EditorState state, int top, boolean editable) {
        int y = top;
        nameCaptionY = y;
        y += CAPTION_H;

        screen.addTabWidget(chip(leftX + 2, y, state::nameStops,
                () -> targetKind == TargetKind.NAME, () -> select(screen, TargetKind.NAME, -1)));

        SmithEditBox nameBox = field(screen, leftX + 2 + CHIP_W + 3, y,
                leftWidth - 4 - CHIP_W - 3, 64, state.nameText(), editable, state::nameText);
        nameBox.setHint(Component.translatable("itemsmith.ui.name.hint")
                .withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
        screen.addTabWidget(nameBox);

        y += FIELD_H + GAP;
        baseNameCaptionY = y;
        y += CAPTION_H;

        screen.addTabWidget(chip(leftX + 2, y, state::itemNameStops,
                () -> targetKind == TargetKind.ITEM_NAME,
                () -> select(screen, TargetKind.ITEM_NAME, -1)));

        SmithEditBox baseNameBox = field(screen, leftX + 2 + CHIP_W + 3, y,
                leftWidth - 4 - CHIP_W - 3, 64, state.itemNameText(), editable, state::itemNameText);
        baseNameBox.setHint(Component.translatable("itemsmith.ui.base_name.hint")
                .withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
        screen.addTabWidget(baseNameBox);

        y += FIELD_H + GAP;
        loreCaptionY = y;
        y += CAPTION_H;

        List<EditorState.LoreLine> lines = state.lore();
        emptyLoreY = lines.isEmpty() ? y : -1;

        int controlsWidth = CHIP_W + 3 + MINI * 3 + 2 + 4;
        int rowWidth = leftWidth - 4 - controlsWidth;

        for (int index = 0; index < lines.size(); index++) {
            EditorState.LoreLine line = lines.get(index);
            int position = index;
            int rowY = y + index * ROW_H;

            screen.addTabWidget(chip(leftX + 2, rowY, () -> line.stops,
                    () -> targetKind == TargetKind.LORE && targetLore == position,
                    () -> select(screen, TargetKind.LORE, position)));

            screen.addTabWidget(field(screen, leftX + 2 + CHIP_W + 3, rowY, rowWidth, 128,
                    line.text, editable, value -> line.text = value));

            int buttonX = leftX + 2 + CHIP_W + 3 + rowWidth + 4;
            screen.addTabWidget(mini(buttonX, rowY, "^", editable && position > 0, () -> {
                state.moveLoreLine(position, -1);
                screen.refreshLayout();
            }));
            screen.addTabWidget(mini(buttonX + MINI + 1, rowY, "v",
                    editable && position < lines.size() - 1, () -> {
                        state.moveLoreLine(position, 1);
                        screen.refreshLayout();
                    }));
            screen.addTabWidget(SmithButton.danger(buttonX + (MINI + 1) * 2, rowY, MINI, FIELD_H,
                    Component.literal("x"), () -> {
                        state.removeLoreLine(position);
                        if (targetKind == TargetKind.LORE && targetLore == position) {
                            targetKind = TargetKind.NAME;
                            targetLore = -1;
                        }
                        screen.refreshLayout();
                    }).enabled(editable));
        }

        y += Math.max(lines.size(), 1) * ROW_H;

        screen.addTabWidget(SmithButton.neutral(leftX + 2, y, leftWidth - 4, FIELD_H,
                Component.translatable("itemsmith.ui.lore.add"), () -> {
                    state.addLoreLine();
                    select(screen, TargetKind.LORE, state.lore().size() - 1);
                }).enabled(editable));

        y += FIELD_H + GAP + 2;
        displayCaptionY = y;
        y += CAPTION_H;

        int valueX = leftX + labelWidth + 4;
        int valueW = leftWidth - labelWidth - 6;

        rarityRowY = y;
        screen.addTabWidget(SmithButton.neutral(valueX, y, valueW, FIELD_H,
                Component.literal(rarityLabel(state.rarity())), () -> {
                    state.rarity(nextRarity(state.rarity()));
                    screen.refreshLayout();
                }).enabled(editable));

        y += ROW_H;
        glintRowY = y;
        screen.addTabWidget(new SmithToggle(valueX, y, valueW, FIELD_H,
                () -> Boolean.TRUE.equals(state.glintOverride()),
                // Off means "no override" rather than "force off": forcing it off would hide
                // the shine on an item that is genuinely enchanted.
                on -> {
                    state.glintOverride(on ? Boolean.TRUE : null);
                    screen.refreshLayout();
                }).enabled(editable));
        screen.addTip(valueX, y, valueW, FIELD_H, translate("itemsmith.ui.field.glint.tip"));

        y += ROW_H;
        dyeRowY = y;
        // Leather dye is grouped with the display flags rather than with the colour workshop:
        // it tints the item's texture, not any text, and sharing the workshop would blur what
        // the selected target means.
        SmithEditBox dyeBox = new SmithEditBox(screen.fontRef(), valueX, y, valueW,
                FIELD_H, Component.literal(""));
        dyeBox.setMaxLength(7);
        dyeBox.setValue(state.dyedColor() == null
                ? "" : String.format(Locale.ROOT, "#%06X", state.dyedColor()));
        dyeBox.setEditable(editable);
        dyeBox.setResponder(value -> {
            if (value.isBlank()) {
                state.dyedColor(null);
                return;
            }
            Integer parsed = ColorPicker.parseHexOrNull(value);
            if (parsed != null) state.dyedColor(parsed);
        });
        screen.addTabWidget(dyeBox);

        y += ROW_H;
        modelRowY = y;
        SmithEditBox modelBox = new SmithEditBox(screen.fontRef(), valueX, y, valueW,
                FIELD_H, Component.literal(""));
        modelBox.setMaxLength(10);
        modelBox.setValue(state.customModelData() == null ? "" : String.valueOf(state.customModelData()));
        modelBox.setEditable(editable);
        modelBox.setFilter(value -> value.matches("\\d{0,10}"));
        modelBox.setResponder(value -> state.customModelData(parseIntOrNull(value)));
        screen.addTabWidget(modelBox);

        leftBottom = y + FIELD_H;
    }

    // -- right pane: the colour workshop --------------------------------------

    private void layoutColourPane(EditorScreen screen, EditorState state, int top, boolean editable) {
        syncPickerFromTarget(state);

        int y = top;
        colourCaptionY = y;
        y += CAPTION_H;

        swatches.clear();
        List<Integer> palette = GradientBuilder.legacyPalette();
        int step = SWATCH + 2;
        for (int i = 0; i < palette.size(); i++) {
            int rgb = palette.get(i);
            ColorSwatch swatch = new ColorSwatch(
                    rightX + 2 + (i % SWATCHES_PER_ROW) * step,
                    y + (i / SWATCHES_PER_ROW) * step,
                    SWATCH, rgb, picked -> applySolid(screen, state, picked, editable));
            swatch.selected(isCurrentColor(state, rgb));
            swatch.active = editable;
            swatches.add(swatch);
            screen.addTabWidget(swatch);
        }
        y += step * 2 + 4;

        int sliderW = rightWidth - 4;
        redSlider = channel(screen, y, sliderW, "R", picker.red(), editable, value -> {
            picker.red(value);
            onChannelChanged(state, editable);
        });
        y += FIELD_H + 3;
        greenSlider = channel(screen, y, sliderW, "G", picker.green(), editable, value -> {
            picker.green(value);
            onChannelChanged(state, editable);
        });
        y += FIELD_H + 3;
        blueSlider = channel(screen, y, sliderW, "B", picker.blue(), editable, value -> {
            picker.blue(value);
            onChannelChanged(state, editable);
        });
        y += FIELD_H + 4;

        int hexWidth = Math.min(62, rightWidth / 2 - 4);
        hexBox = new SmithEditBox(screen.fontRef(), rightX + 2, y, hexWidth, FIELD_H,
                Component.literal("#RRGGBB"));
        hexBox.setMaxLength(7);
        hexBox.setValue(picker.hex());
        hexBox.setEditable(editable);
        hexBox.setResponder(value -> {
            if (syncing || !editable) return;
            // A half-typed value is ignored rather than reset, so the field stays usable
            // while it is being typed.
            if (!picker.parseHex(value)) return;
            setStops(state, List.of(picker.rgb()));
            syncSlidersFromPicker();
            refreshSwatchSelection(state);
        });
        screen.addTabWidget(hexBox);

        screen.addTabWidget(SmithButton.neutral(rightX + hexWidth + 6, y,
                rightWidth - hexWidth - 8, FIELD_H,
                Component.translatable("itemsmith.ui.gradient.none"), () -> {
                    setStops(state, List.of());
                    refreshSwatchSelection(state);
                }).enabled(editable));

        y += FIELD_H + GAP + 2;
        gradientCaptionY = y;
        y += CAPTION_H;

        int stopW = (rightWidth - 4 - MINI - 4) / 3;
        for (int i = 0; i < gradientHex.length; i++) {
            int index = i;
            SmithEditBox stopBox = new SmithEditBox(screen.fontRef(),
                    rightX + 2 + i * (stopW + 2), y, stopW, FIELD_H, Component.literal(""));
            stopBox.setMaxLength(7);
            stopBox.setValue(gradientHex[i]);
            stopBox.setEditable(editable);
            stopBox.setResponder(value -> gradientHex[index] = value);
            screen.addTabWidget(stopBox);
        }
        screen.addTabWidget(SmithButton.accent(rightX + 2 + 3 * (stopW + 2), y, MINI, FIELD_H,
                Component.literal(">"), () -> {
                    List<Integer> stops = parseStops();
                    if (stops.size() < 2) return;
                    setStops(state, stops);
                    refreshSwatchSelection(state);
                }).enabled(editable));

        y += FIELD_H + 4;
        int presetW = (rightWidth - 4 - 4) / 3;
        screen.addTabWidget(preset(state, rightX + 2, y, presetW,
                "itemsmith.ui.gradient.fire", GradientBuilder.PRESET_FIRE, editable));
        screen.addTabWidget(preset(state, rightX + 2 + presetW + 2, y, presetW,
                "itemsmith.ui.gradient.ice", GradientBuilder.PRESET_ICE, editable));
        screen.addTabWidget(preset(state, rightX + 2 + (presetW + 2) * 2, y, presetW,
                "itemsmith.ui.gradient.rainbow", GradientBuilder.PRESET_RAINBOW, editable));

        y += FIELD_H + GAP;
        y = layoutSkins(screen, state, y, editable);
        rightBottom = y;
    }

    /**
     * The shape picker.
     *
     * <p>Every shape there is, the item's own first and the server's last, each drawn as the
     * item itself. The grid takes the columns the pane allows and as many rows as it needs:
     * a server may add any number of models.</p>
     */
    private int layoutSkins(EditorScreen screen, EditorState state, int top, boolean editable) {
        skinCaptionY = top;
        int y = top + CAPTION_H;

        if (skinCount() > SKIN_SEARCH_FROM) {
            SmithEditBox search = new SmithEditBox(screen.fontRef(), rightX + 2, y,
                    rightWidth - 4, FIELD_H, Component.literal(""));
            search.setMaxLength(32);
            search.setValue(skinFilter);
            search.setHint(Component.translatable("itemsmith.skin.search")
                    .withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
            search.setResponder(value -> {
                skinFilter = value;
                screen.refreshLayout();
            });
            screen.addTabWidget(search);
            y += ROW_H;
        }

        var current = state.skin();
        int columns = skinColumns(rightWidth);
        List<com.itemsmith.visual.ItemSkin> cells = skins();

        for (int i = 0; i < cells.size(); i++) {
            var skin = cells.get(i);
            int bx = rightX + 2 + (i % columns) * (SKIN_CELL + SKIN_GAP);
            int by = y + (i / columns) * (SKIN_CELL + SKIN_GAP);

            Component name = skinName(skin);
            ItemStack icon = state.original().copyWithCount(1);
            com.itemsmith.visual.SkinStorage.write(icon, skin);

            SkinCell cell = new SkinCell(bx, by, SKIN_CELL, icon, name,
                    java.util.Objects.equals(skin, current), () -> {
                        state.skin(skin);
                        screen.refreshLayout();
                    });
            cell.active = editable;
            screen.addTabWidget(cell);
            screen.addTip(bx, by, SKIN_CELL, SKIN_CELL, name.getString());
        }

        int rows = (cells.size() + columns - 1) / columns;
        return y + rows * (SKIN_CELL + SKIN_GAP);
    }

    private static int skinCount() {
        return com.itemsmith.visual.ItemSkin.ALL.size()
                + com.itemsmith.visual.ItemSkin.customSkins().size() + 1;
    }

    private static int skinColumns(int paneWidth) {
        return Math.max(1, (paneWidth - 4 + SKIN_GAP) / (SKIN_CELL + SKIN_GAP));
    }

    private int skinsHeight(int paneWidth) {
        int columns = skinColumns(paneWidth);
        int rows = (skins().size() + columns - 1) / columns;
        return CAPTION_H + (skinCount() > SKIN_SEARCH_FROM ? ROW_H : 0)
                + rows * (SKIN_CELL + SKIN_GAP);
    }

    /** The item's own shape, then every skin whose name matches the filter. */
    private List<com.itemsmith.visual.ItemSkin> skins() {
        String wanted = skinFilter.trim().toLowerCase(Locale.ROOT);
        List<com.itemsmith.visual.ItemSkin> found = new ArrayList<>();
        if (wanted.isEmpty()) found.add(null);

        for (var skin : com.itemsmith.visual.ItemSkin.ALL) found.add(skin);
        found.addAll(com.itemsmith.visual.ItemSkin.customSkins());
        found.removeIf(skin -> skin != null
                && !skinName(skin).getString().toLowerCase(Locale.ROOT).contains(wanted));
        return found;
    }

    private static Component skinName(com.itemsmith.visual.ItemSkin skin) {
        return skin == null ? Component.translatable("itemsmith.skin.none") : skin.label();
    }

    // -- captions and static text --------------------------------------------

    @Override
    public void renderContent(GuiGraphics g, Font font, EditorState state, int mouseX, int mouseY) {
        // Two cards, drawn before anything else so every control sits on a surface rather
        // than floating on the window background. This is what separates a form from a list
        // of loose widgets.
        Theme.card(g, leftX - 2, paneTop - 5, leftWidth + 2, leftBottom - paneTop + 9);
        Theme.card(g, rightX - 2, paneTop - 5, rightWidth + 2, rightBottom - paneTop + 9);

        Theme.section(g, font, translate("itemsmith.ui.section.name"),
                leftX + 2, nameCaptionY, leftWidth - 4);
        Theme.section(g, font, translate("itemsmith.ui.section.base_name"),
                leftX + 2, baseNameCaptionY, leftWidth - 4);
        Theme.section(g, font, translate("itemsmith.ui.section.lore"),
                leftX + 2, loreCaptionY, leftWidth - 4);
        Theme.section(g, font, translate("itemsmith.ui.section.misc"),
                leftX + 2, displayCaptionY, leftWidth - 4);

        if (emptyLoreY >= 0) {
            g.drawString(font, translate("itemsmith.ui.lore.empty"),
                    leftX + 4, emptyLoreY + 3, Theme.TEXT_MUTE, true);
        }

        g.drawString(font, translate("itemsmith.ui.field.rarity"),
                leftX + 2, rarityRowY + 3, Theme.TEXT_DIM, true);
        g.drawString(font, translate("itemsmith.ui.field.glint"),
                leftX + 2, glintRowY + 3, Theme.TEXT_DIM, true);
        g.drawString(font, translate("itemsmith.ui.field.dye"),
                leftX + 2, dyeRowY + 3, Theme.TEXT_DIM, true);
        g.drawString(font, translate("itemsmith.ui.field.model_data"),
                leftX + 2, modelRowY + 3, Theme.TEXT_DIM, true);

        // Naming the target is what makes a single shared workshop unambiguous.
        Theme.section(g, font,
                translate("itemsmith.ui.section.color") + " — " + targetLabel(),
                rightX + 2, colourCaptionY, rightWidth - 4);
        Theme.section(g, font, translate("itemsmith.ui.section.skin") + " — "
                        + skinName(state.skin()).getString(),
                rightX, skinCaptionY, rightWidth);
        Theme.section(g, font, translate("itemsmith.ui.section.gradient"),
                rightX + 2, gradientCaptionY, rightWidth - 4);
    }

    // -- colour target -------------------------------------------------------

    private void select(EditorScreen screen, TargetKind kind, int loreIndex) {
        this.targetKind = kind;
        this.targetLore = loreIndex;
        screen.refreshLayout();
    }

    private void clampTarget(EditorState state) {
        if (targetKind == TargetKind.LORE
                && (targetLore < 0 || targetLore >= state.lore().size())) {
            targetKind = TargetKind.NAME;
            targetLore = -1;
        }
    }

    private List<Integer> targetStops(EditorState state) {
        return switch (targetKind) {
            case NAME -> state.nameStops();
            case ITEM_NAME -> state.itemNameStops();
            case LORE -> state.lore().get(targetLore).stops;
        };
    }

    private void setStops(EditorState state, List<Integer> stops) {
        List<Integer> target = targetStops(state);
        target.clear();
        target.addAll(stops);
    }

    private String targetLabel() {
        return switch (targetKind) {
            case NAME -> translate("itemsmith.ui.section.name");
            case ITEM_NAME -> translate("itemsmith.ui.section.base_name");
            case LORE -> translate("itemsmith.ui.section.lore") + " " + (targetLore + 1);
        };
    }

    // -- colour plumbing -----------------------------------------------------

    private void applySolid(EditorScreen screen, EditorState state, int rgb, boolean editable) {
        if (!editable) return;
        picker.set(rgb);
        setStops(state, List.of(rgb));
        syncSlidersFromPicker();
        syncHexFromPicker();
        refreshSwatchSelection(state);
    }

    private void onChannelChanged(EditorState state, boolean editable) {
        if (!editable) return;
        setStops(state, List.of(picker.rgb()));
        syncHexFromPicker();
        refreshSwatchSelection(state);
    }

    /** Seeds the picker from the colour the selected field already carries. */
    private void syncPickerFromTarget(EditorState state) {
        List<Integer> stops = targetStops(state);
        if (!stops.isEmpty()) picker.set(stops.get(0));
    }

    /** Pushes the picker onto the three handles, after the hex field or a swatch. */
    private void syncSlidersFromPicker() {
        if (redSlider == null) return;
        redSlider.setChannelValue(picker.red());
        greenSlider.setChannelValue(picker.green());
        blueSlider.setChannelValue(picker.blue());
    }

    private void syncHexFromPicker() {
        if (hexBox == null) return;
        syncing = true;
        try {
            hexBox.setValue(picker.hex());
        } finally {
            syncing = false;
        }
    }

    private void refreshSwatchSelection(EditorState state) {
        for (ColorSwatch swatch : swatches) swatch.selected(false);

        List<Integer> stops = targetStops(state);
        if (stops.size() != 1) return;

        List<Integer> palette = GradientBuilder.legacyPalette();
        for (int i = 0; i < palette.size() && i < swatches.size(); i++) {
            if (palette.get(i).equals(stops.get(0))) swatches.get(i).selected(true);
        }
    }

    private boolean isCurrentColor(EditorState state, int rgb) {
        List<Integer> stops = targetStops(state);
        return stops.size() == 1 && stops.get(0) == rgb;
    }

    private List<Integer> parseStops() {
        List<Integer> stops = new ArrayList<>();
        for (String hex : gradientHex) {
            Integer parsed = ColorPicker.parseHexOrNull(hex);
            if (parsed != null) stops.add(parsed);
        }
        return stops;
    }

    // -- small builders ------------------------------------------------------

    private ColorChip chip(int x, int y, java.util.function.Supplier<List<Integer>> stops,
                           java.util.function.BooleanSupplier isTarget, Runnable onSelect) {
        return new ColorChip(x, y, CHIP_W, FIELD_H, stops, isTarget, onSelect);
    }

    private SmithEditBox field(EditorScreen screen, int x, int y, int width, int maxLength,
                               String value, boolean editable,
                               java.util.function.Consumer<String> onChange) {
        SmithEditBox box = new SmithEditBox(screen.fontRef(), x, y, width, FIELD_H,
                Component.literal(""));
        // A longer text made by a command must not be cut by the first key pressed.
        box.setMaxLength(Math.max(maxLength, value.length()));
        box.setValue(value);
        box.setEditable(editable);
        box.setResponder(onChange);
        return box;
    }

    private ChannelSlider channel(EditorScreen screen, int y, int w, String caption,
                                  int value, boolean editable, IntConsumer onChange) {
        ChannelSlider slider = new ChannelSlider(rightX + 2, y, w, FIELD_H, caption, value, onChange);
        slider.active = editable;
        screen.addTabWidget(slider);
        return slider;
    }

    private SmithButton mini(int x, int y, String label, boolean enabled, Runnable action) {
        return SmithButton.neutral(x, y, MINI, FIELD_H, Component.literal(label), action)
                .enabled(enabled);
    }

    private SmithButton preset(EditorState state, int x, int y, int w,
                               String key, List<Integer> stops, boolean editable) {
        return SmithButton.neutral(x, y, w, FIELD_H, Component.translatable(key), () -> {
            setStops(state, stops);
            refreshSwatchSelection(state);
        }).enabled(editable);
    }

    private static String rarityLabel(Rarity rarity) {
        if (rarity == null) return translate("itemsmith.ui.rarity.default");
        String id = rarity.name().toLowerCase(Locale.ROOT);
        return id.substring(0, 1).toUpperCase(Locale.ROOT) + id.substring(1);
    }

    /** Cycles default -> common -> uncommon -> rare -> epic -> default. */
    private static Rarity nextRarity(Rarity current) {
        Rarity[] values = Rarity.values();
        if (current == null) return values[0];
        int next = current.ordinal() + 1;
        return next >= values.length ? null : values[next];
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }

    static Integer parseIntOrNull(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
