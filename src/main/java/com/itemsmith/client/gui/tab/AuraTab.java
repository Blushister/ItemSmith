package com.itemsmith.client.gui.tab;

import com.itemsmith.client.gui.EditorScreen;
import com.itemsmith.client.gui.EditorTab;
import com.itemsmith.client.gui.Metrics;
import com.itemsmith.client.gui.part.AuraStage;
import com.itemsmith.client.gui.Theme;
import com.itemsmith.client.gui.widget.ChannelSlider;
import com.itemsmith.client.gui.widget.ColorSwatch;
import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.gui.widget.SmithEditBox;
import com.itemsmith.client.gui.widget.SmithToggle;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.client.visual.AuraCatalogue;
import com.itemsmith.permission.PermissionNodes;
import com.itemsmith.visual.Aura;
import com.itemsmith.visual.AuraPattern;
import com.itemsmith.visual.AuraSound;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;
import java.util.Locale;

/**
 * The item's permanent look.
 *
 * <p>Laid out as the sentence it is: a <em>particle</em> arranged in a <em>pattern</em>, at
 * some density and size, shown in some places. The pattern picker is the tab's centre of
 * gravity because it is the choice that changes what the thing looks like; everything else
 * tunes a decision already made.</p>
 *
 * <p>Nothing here reaches the server at runtime. The whole tab writes one small tag that
 * travels inside the item, and the client that can see the item draws it.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class AuraTab implements EditorTab {

    private static final int FIELD_H = Metrics.FIELD;
    private static final int ROW_H = Metrics.ROW;
    private static final int CAPTION_H = Metrics.CAPTION;
    private static final int GAP = Metrics.GAP;

    /** Rows of pattern buttons; the enum is nine long, so three by three. */
    private static final int PATTERN_COLUMNS = 3;

    private static final int SWATCH = 12;

    private static final int[] PALETTE = {
            0xFFFFFF, 0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55,
            0x55FFFF, 0x5555FF, 0xAA00AA, 0xFF55FF, 0x202020
    };

    /** What an untouched tab shows, so the fields never disagree with what saving would do. */
    private static final Aura DEFAULTS = new Aura();

    private String particleFilter = "";

    private int leftX;
    private int rightX;
    private int leftWidth;
    private int rightWidth;
    private int labelWidth;

    private int paneTop;
    private int stageTop;
    private int patternCaptionY;
    private int patternTop;
    private int particleCaptionY;
    private int particleRowY;
    private int suggestionTop;
    private int shapeCaptionY;
    private final int[] shapeRowY = new int[3];
    private int colourCaptionY;
    private int colourRowY;
    private int channelTop;
    private int whereCaptionY;
    private final int[] whereRowY = new int[3];
    private int soundCaptionY;
    private final int[] soundRowY = new int[AuraSound.values().length];
    private int hintY;

    private int suggestionCount;

    @Override
    public String labelKey() {
        return "itemsmith.ui.tab.aura";
    }

    @Override
    public String requiredNode() {
        return PermissionNodes.VISUALS;
    }

    /** Drawn under the controls that change it, rather than in a tab of its own. */
    private final AuraStage stage = new AuraStage();

    @Override
    public int requiredHeight(EditorState state, int width) {
        int patternRows = (AuraPattern.values().length + PATTERN_COLUMNS - 1) / PATTERN_COLUMNS;

        int left = CAPTION_H + patternRows * ROW_H + GAP
                + CAPTION_H + ROW_H + particleRows() * ROW_H + GAP
                + Metrics.NOTE * 2;
        int right = CAPTION_H + ROW_H * 3 + GAP
                + CAPTION_H + ROW_H + SWATCH + 4 + ROW_H * 3 + GAP
                + CAPTION_H + ROW_H * 3 + GAP
                + CAPTION_H + ROW_H * AuraSound.values().length;
        return Math.max(left, right) + GAP + AuraStage.height();
    }

    /** What the controls occupy, so the stage knows where to start. */
    private int controlsHeight(EditorState state, int width) {
        return requiredHeight(state, width) - GAP - AuraStage.height();
    }

    /**
     * Columns in the particle grid.
     *
     * <p>It was a single column of eight rows, which quietly hid every particle past the
     * eighth: the six added most recently existed, were registered, and could not be reached
     * without already knowing their names. A grid shows the lot, and the tab scrolls.</p>
     */
    private static final int PARTICLE_COLUMNS = 3;

    /** Far more than the catalogue holds. A cap here is a particle nobody can find. */
    private static final int PARTICLE_LIMIT = 96;

    private int particleRows() {
        int found = matches().size();
        return (found + PARTICLE_COLUMNS - 1) / PARTICLE_COLUMNS;
    }

    private List<String> matches() {
        return AuraCatalogue.search(particleFilter, PARTICLE_LIMIT);
    }

    // -- layout --------------------------------------------------------------

    @Override
    public void layout(EditorScreen screen, EditorState state, int x, int y, int width, int height) {
        boolean editable = state.may(PermissionNodes.VISUALS);

        leftWidth = (width - GAP) * 52 / 100;
        rightWidth = width - GAP - leftWidth;
        leftX = x;
        rightX = x + leftWidth + GAP;
        labelWidth = Metrics.labelColumn(rightWidth);
        paneTop = y;

        layoutPatterns(screen, state, y, editable);
        layoutParticle(screen, state, editable);
        layoutShape(screen, state, y, editable);
        layoutColour(screen, state, editable);
        layoutWhere(screen, state, editable);
        layoutSounds(screen, state, editable);

        stageTop = y + controlsHeight(state, width) + GAP;
        stage.layout(screen, x, stageTop, width);
    }

    /**
     * The sound layers, one toggle each.
     *
     * <p>Flipping one on plays it once at the listener, because a list of seven names says
     * nothing about what they sound like and the alternative is applying, closing, listening
     * and reopening -- the loop the preview tab exists to end.</p>
     */
    private void layoutSounds(EditorScreen screen, EditorState state, boolean editable) {
        soundCaptionY = whereRowY[2] + ROW_H + GAP;
        int y = soundCaptionY + CAPTION_H;

        int toggleX = rightX + labelWidth + 4;
        Aura aura = state.aura();
        AuraSound[] layers = AuraSound.values();

        for (int i = 0; i < layers.length; i++) {
            AuraSound layer = layers[i];
            soundRowY[i] = y;

            toggle(screen, toggleX, y, editable,
                    () -> aura != null && aura.sounds(layer),
                    value -> {
                        state.auraOrNew().sound(layer, value);
                        if (value) com.itemsmith.client.visual.AuraSoundPlayer.audition(layer);
                        screen.refreshLayout();
                    });
            screen.addTip(rightX, y, rightWidth, FIELD_H,
                    Component.translatable(layer.descriptionKey()).getString());
            y += ROW_H;
        }
    }

    /**
     * The pattern grid.
     *
     * <p>Buttons rather than a cycling field: nine options that each look completely
     * different are a thing you scan, not a thing you step through one click at a time.</p>
     */
    private void layoutPatterns(EditorScreen screen, EditorState state, int top, boolean editable) {
        patternCaptionY = top;
        patternTop = top + CAPTION_H;

        Aura aura = state.aura();
        int cellW = (leftWidth - (PATTERN_COLUMNS - 1) * 3) / PATTERN_COLUMNS;

        AuraPattern[] patterns = AuraPattern.values();
        for (int i = 0; i < patterns.length; i++) {
            AuraPattern pattern = patterns[i];
            int column = i % PATTERN_COLUMNS;
            int row = i / PATTERN_COLUMNS;

            int bx = leftX + column * (cellW + 3);
            int by = patternTop + row * ROW_H;

            boolean chosen = aura != null && aura.pattern() == pattern;
            Component label = Component.translatable(pattern.translationKey());

            SmithButton button = chosen
                    ? SmithButton.accent(bx, by, cellW, FIELD_H, label, () -> {})
                    : SmithButton.neutral(bx, by, cellW, FIELD_H, label, () -> {
                        state.auraOrNew().pattern(pattern);
                        screen.refreshLayout();
                    });
            button.enabled(editable);
            screen.addTabWidget(button);
            screen.addTip(bx, by, cellW, FIELD_H,
                    Component.translatable(pattern.descriptionKey()).getString());
        }
    }

    /** Search box plus the shortlist it filters; free text is allowed for anything else. */
    private void layoutParticle(EditorScreen screen, EditorState state, boolean editable) {
        int patternRows = (AuraPattern.values().length + PATTERN_COLUMNS - 1) / PATTERN_COLUMNS;

        particleCaptionY = patternTop + patternRows * ROW_H + GAP;
        particleRowY = particleCaptionY + CAPTION_H;

        Aura aura = state.aura();

        SmithEditBox field = new SmithEditBox(screen.fontRef(), leftX, particleRowY,
                leftWidth, FIELD_H, Component.literal(""));
        field.setMaxLength(64);
        field.setValue(aura == null ? Aura.DEFAULT_PARTICLE : aura.particle());
        field.setEditable(editable);
        field.setResponder(text -> {
            particleFilter = text;
            state.auraOrNew().particle(text);
            screen.refreshLayout();
        });
        screen.addTabWidget(field);

        suggestionTop = particleRowY + ROW_H;

        List<String> found = matches();
        suggestionCount = found.size();

        String current = aura == null ? Aura.DEFAULT_PARTICLE : aura.particle();
        int cellW = (leftWidth - (PARTICLE_COLUMNS - 1) * 3) / PARTICLE_COLUMNS;

        for (int i = 0; i < found.size(); i++) {
            String id = found.get(i);
            int bx = leftX + (i % PARTICLE_COLUMNS) * (cellW + 3);
            int by = suggestionTop + (i / PARTICLE_COLUMNS) * ROW_H;

            Component label = Component.literal(shortId(id));
            boolean chosen = id.equals(current);

            SmithButton pick = chosen
                    ? SmithButton.accent(bx, by, cellW, FIELD_H, label, () -> {})
                    : SmithButton.neutral(bx, by, cellW, FIELD_H, label, () -> {
                        state.auraOrNew().particle(id);
                        particleFilter = "";
                        screen.refreshLayout();
                    });
            pick.enabled(editable);
            screen.addTabWidget(pick);

            // The short name is what fits in a cell; the tip carries the id you would type.
            screen.addTip(bx, by, cellW, FIELD_H, id);
        }

        hintY = suggestionTop + particleRows() * ROW_H + 2;
    }

    /** Density, size, speed. */
    private void layoutShape(EditorScreen screen, EditorState state, int top, boolean editable) {
        shapeCaptionY = top;
        int y = top + CAPTION_H;

        int valueX = rightX + labelWidth + 4;
        int valueW = rightWidth - labelWidth - 6;

        Aura aura = state.aura();

        shapeRowY[0] = y;
        number(screen, valueX, y, valueW, editable,
                aura == null ? DEFAULTS.density() : aura.density(),
                Aura.MIN_DENSITY, Aura.MAX_DENSITY,
                value -> state.auraOrNew().density(value));
        y += ROW_H;

        shapeRowY[1] = y;
        decimal(screen, valueX, y, valueW, editable,
                aura == null ? DEFAULTS.radius() : aura.radius(),
                value -> state.auraOrNew().radius(value));
        y += ROW_H;

        shapeRowY[2] = y;
        decimal(screen, valueX, y, valueW, editable,
                aura == null ? DEFAULTS.speed() : aura.speed(),
                value -> state.auraOrNew().speed(value));
    }

    /**
     * The tint.
     *
     * <p>Only some particles carry a colour at all -- an end rod is the colour an end rod is.
     * The controls go dead for the rest rather than offering a setting that would silently do
     * nothing, and the caption says which particles accept one.</p>
     */
    private void layoutColour(EditorScreen screen, EditorState state, boolean editable) {
        colourCaptionY = shapeRowY[2] + ROW_H + GAP;
        colourRowY = colourCaptionY + CAPTION_H;

        Aura aura = state.aura();
        boolean tintable = aura != null && AuraCatalogue.colourable(aura.particle());
        boolean live = editable && tintable;

        int current = aura == null || aura.color() == Aura.NO_COLOR ? 0xFFFFFF : aura.color();

        for (int i = 0; i < PALETTE.length; i++) {
            int colour = PALETTE[i];
            int cx = rightX + i * (SWATCH + 2);
            if (cx + SWATCH > rightX + rightWidth) break;

            ColorSwatch swatch = new ColorSwatch(cx, colourRowY, SWATCH, colour,
                    picked -> {
                        state.auraOrNew().color(picked);
                        screen.refreshLayout();
                    });
            swatch.selected(aura != null && aura.color() == colour);
            swatch.active = live;
            screen.addTabWidget(swatch);
        }

        channelTop = colourRowY + SWATCH + 4;

        String[] captions = {"R", "G", "B"};
        int[] shifts = {16, 8, 0};

        for (int i = 0; i < 3; i++) {
            int shift = shifts[i];
            ChannelSlider slider = new ChannelSlider(rightX, channelTop + i * ROW_H,
                    rightWidth, FIELD_H, captions[i], (current >> shift) & 0xFF,
                    value -> {
                        Aura target = state.auraOrNew();
                        int base = target.color() == Aura.NO_COLOR ? 0xFFFFFF : target.color();
                        target.color((base & ~(0xFF << shift)) | (value << shift));
                    });
            slider.active = live;
            screen.addTabWidget(slider);
        }
    }

    /** Where the aura shows: in hand, worn, on the ground. */
    private void layoutWhere(EditorScreen screen, EditorState state, boolean editable) {
        whereCaptionY = channelTop + ROW_H * 3 + GAP;
        int y = whereCaptionY + CAPTION_H;

        int toggleX = rightX + labelWidth + 4;
        Aura aura = state.aura();

        whereRowY[0] = y;
        toggle(screen, toggleX, y, editable,
                () -> aura != null && aura.held(),
                value -> { state.auraOrNew().held(value); screen.refreshLayout(); });
        y += ROW_H;

        whereRowY[1] = y;
        toggle(screen, toggleX, y, editable,
                () -> aura != null && aura.worn(),
                value -> { state.auraOrNew().worn(value); screen.refreshLayout(); });
        y += ROW_H;

        whereRowY[2] = y;
        toggle(screen, toggleX, y, editable,
                () -> aura != null && aura.dropped(),
                value -> { state.auraOrNew().dropped(value); screen.refreshLayout(); });
    }

    private void toggle(EditorScreen screen, int x, int y, boolean editable,
                        java.util.function.BooleanSupplier state,
                        java.util.function.Consumer<Boolean> onToggle) {
        SmithToggle widget = new SmithToggle(x, y, 24, FIELD_H, state, onToggle);
        widget.enabled(editable);
        screen.addTabWidget(widget);
    }

    private void number(EditorScreen screen, int x, int y, int w, boolean editable,
                        int value, int min, int max, java.util.function.IntConsumer onChange) {
        SmithEditBox box = new SmithEditBox(screen.fontRef(), x, y, w, FIELD_H,
                Component.literal(""));
        box.setMaxLength(3);
        box.setValue(String.valueOf(value));
        box.setEditable(editable);
        box.setFilter(text -> text.matches("\\d{0,3}"));
        box.setResponder(text -> {
            Integer parsed = AppearanceTab.parseIntOrNull(text);
            if (parsed != null) onChange.accept(Math.max(min, Math.min(max, parsed)));
        });
        screen.addTabWidget(box);
    }

    private void decimal(EditorScreen screen, int x, int y, int w, boolean editable,
                         double value, java.util.function.DoubleConsumer onChange) {
        SmithEditBox box = new SmithEditBox(screen.fontRef(), x, y, w, FIELD_H,
                Component.literal(""));
        box.setMaxLength(5);
        box.setValue(String.format(Locale.ROOT, "%.2f", value));
        box.setEditable(editable);
        box.setFilter(text -> text.matches("\\d{0,2}(\\.\\d{0,2})?"));
        box.setResponder(text -> {
            try {
                if (!text.isBlank()) onChange.accept(Double.parseDouble(text));
            } catch (NumberFormatException ignored) {
                // The filter already rejects anything unparseable; a lone "." can slip past.
            }
        });
        screen.addTabWidget(box);
    }

    // -- rendering -----------------------------------------------------------

    @Override
    public void renderContent(GuiGraphics g, Font font, EditorState state, int mouseX, int mouseY) {
        Theme.section(g, font, translate("itemsmith.aura.pattern"), leftX, patternCaptionY, leftWidth);
        Theme.section(g, font, translate("itemsmith.aura.particle"), leftX, particleCaptionY, leftWidth);

        if (suggestionCount == 0) {
            g.drawString(font, translate("itemsmith.aura.no_particle"), leftX, suggestionTop + 2,
                    Theme.TEXT_MUTE, true);
        }

        g.drawString(font, translate("itemsmith.aura.free_text"), leftX, hintY + 4,
                Theme.TEXT_MUTE, true);

        Theme.section(g, font, translate("itemsmith.aura.shape"), rightX, shapeCaptionY, rightWidth);
        label(g, font, "itemsmith.aura.density", shapeRowY[0]);
        label(g, font, "itemsmith.aura.radius", shapeRowY[1]);
        label(g, font, "itemsmith.aura.speed", shapeRowY[2]);

        Theme.section(g, font, translate("itemsmith.aura.colour"), rightX, colourCaptionY, rightWidth);

        Aura aura = state.aura();
        if (aura != null && !AuraCatalogue.colourable(aura.particle())) {
            g.drawString(font, translate("itemsmith.aura.no_tint"),
                    rightX, channelTop + ROW_H * 3 - 8, Theme.TEXT_MUTE, true);
        }

        Theme.section(g, font, translate("itemsmith.aura.where"), rightX, whereCaptionY, rightWidth);
        label(g, font, "itemsmith.aura.held", whereRowY[0]);
        label(g, font, "itemsmith.aura.worn", whereRowY[1]);
        label(g, font, "itemsmith.aura.dropped", whereRowY[2]);

        Theme.section(g, font, translate("itemsmith.aura.sounds"), rightX, soundCaptionY, rightWidth);
        AuraSound[] layers = AuraSound.values();
        for (int i = 0; i < layers.length; i++) {
            g.drawString(font, translate(layers[i].translationKey()), rightX, soundRowY[i] + 3,
                    Theme.TEXT_DIM, true);
        }

        stage.render(g, font, state, state.toStack());
    }

    private void label(GuiGraphics g, Font font, String key, int y) {
        g.drawString(font, translate(key), rightX, y + 3, Theme.TEXT_DIM, true);
    }

    private static String shortId(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
