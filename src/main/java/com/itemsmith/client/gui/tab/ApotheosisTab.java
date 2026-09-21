package com.itemsmith.client.gui.tab;

import com.itemsmith.client.gui.EditorScreen;
import com.itemsmith.client.gui.EditorTab;
import com.itemsmith.client.gui.Metrics;
import com.itemsmith.client.gui.Theme;
import com.itemsmith.client.gui.widget.LevelSlider;
import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.gui.widget.SmithEditBox;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.compat.apotheosis.ApotheosisCompat;
import com.itemsmith.compat.apotheosis.ApotheosisGear;
import com.itemsmith.permission.PermissionNodes;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The item as Apotheosis sees it: a rarity band, some sockets, some affixes.
 *
 * <p>Only shown on a server that runs Apotheosis, which is what makes the tab honest. An
 * editor that offers a control doing nothing is worse than one that offers nothing: the staff
 * member sets a legendary rarity, hands out the item and finds out from the player.</p>
 *
 * <p>The first version of this tab was that failure in miniature. It listed every affix the
 * pack had loaded, several hundred of them, under ids differing only in their last word, and
 * let any of them be put on any item at a level typed as a decimal. Apotheosis then ignored
 * most of what was chosen, because an affix applies only to items of a fitting loot category
 * <em>and</em> only when the item has a rarity at all -- so the tab appeared to work, saved
 * without complaint, and produced nothing.</p>
 *
 * <p>So it now reads as the order the decisions are actually made in. The rarity comes first
 * and gates the rest, because without one Apotheosis will not look at an affix. The affixes
 * offered are the ones Apotheosis says would apply to <em>this</em> item at <em>that</em>
 * rarity, under the names it gives them. And a level is a proportion on a slider, not a number
 * out of two that nobody can be expected to know the meaning of.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ApotheosisTab implements EditorTab {

    private static final int FIELD_H = Metrics.FIELD;
    private static final int ROW_H = Metrics.ROW;
    private static final int CAPTION_H = Metrics.CAPTION;
    private static final int NOTE_H = Metrics.NOTE;
    private static final int GAP = Metrics.GAP;

    /** Rarities are few and each is a colour: three to a row reads as a palette. */
    private static final int RARITY_COLUMNS = 3;

    /** How many affixes the search offers at once. Past this, refine the search. */
    private static final int SUGGESTION_LIMIT = 18;

    /** The strip of rarity colour drawn across the top of each band button. */
    private static final int BAND_H = 2;

    private String affixFilter = "";

    private int leftX;
    private int rightX;
    private int leftWidth;
    private int rightWidth;

    private int rarityCaptionY;
    private int rarityTop;
    private int rarityCellW;
    private int socketCaptionY;
    private int socketRowY;
    private int socketNoteY;

    private int affixCaptionY;
    private int chosenTop;
    private int searchY;
    private int suggestionTop;

    /** The ids behind the rarity grid, in the order it draws them: "" first, then the bands. */
    private List<String> bands = List.of();
    private List<String> chosen = List.of();
    private List<String> suggestions = List.of();

    /** Whether the tab belongs in the strip at all on this server. */
    public static boolean applies() {
        return ApotheosisCompat.available()
                && com.itemsmith.config.ItemsmithConfig.INSTANCE.apotheosisEnabled.get();
    }

    @Override
    public String labelKey() {
        return "itemsmith.ui.tab.apotheosis";
    }

    @Override
    public String requiredNode() {
        return PermissionNodes.APOTHEOSIS;
    }

    @Override
    public int requiredHeight(EditorState state, int width) {
        int rarityRows = (bandIds().size() + RARITY_COLUMNS - 1) / RARITY_COLUMNS;

        int left = CAPTION_H + rarityRows * ROW_H + NOTE_H + GAP
                + CAPTION_H + ROW_H + NOTE_H;

        int right = CAPTION_H
                + Math.max(1, chosenIds(state).size()) * ROW_H + GAP
                + ROW_H + suggestions.size() * ROW_H + NOTE_H;

        return Math.max(left, right);
    }

    // -- the lists the tab is built from --------------------------------------

    /** The rarity buttons: "no rarity" and then whatever the pack loaded. */
    private List<String> bandIds() {
        List<String> loaded = ApotheosisCompat.rarityIds();
        if (bands.size() != loaded.size() + 1) {
            List<String> built = new ArrayList<>(loaded.size() + 1);
            built.add("");
            built.addAll(loaded);
            bands = List.copyOf(built);
        }
        return bands;
    }

    private List<String> chosenIds(EditorState state) {
        chosen = List.copyOf(state.gear().affixes().keySet());
        return chosen;
    }

    /**
     * What can still be added: affixes that fit this item at this rarity, matching the search.
     *
     * <p>Searched on the name Apotheosis gives as well as on the id, because that is what the
     * list shows and therefore what somebody will type.</p>
     */
    private List<String> searchAffixes(EditorState state) {
        String rarity = state.gear().rarity();
        if (rarity.isEmpty()) return List.of();

        String needle = affixFilter.toLowerCase(Locale.ROOT).trim();
        Map<String, Float> already = state.gear().affixes();
        ItemStack stack = state.original();

        List<String> found = new ArrayList<>();
        for (String id : ApotheosisCompat.affixesFor(stack, rarity)) {
            if (already.containsKey(id)) continue;
            if (!needle.isEmpty()
                    && !id.toLowerCase(Locale.ROOT).contains(needle)
                    && !ApotheosisCompat.affixName(id).toLowerCase(Locale.ROOT).contains(needle)) {
                continue;
            }

            found.add(id);
            if (found.size() >= SUGGESTION_LIMIT) break;
        }
        return List.copyOf(found);
    }

    // -- layout ----------------------------------------------------------------

    @Override
    public void layout(EditorScreen screen, EditorState state, int x, int y, int width, int height) {
        boolean editable = state.may(PermissionNodes.APOTHEOSIS);

        leftWidth = (width - GAP) * 45 / 100;
        rightWidth = width - GAP - leftWidth;
        leftX = x;
        rightX = x + leftWidth + GAP;

        // Affixes that do not fit this item are dropped on the way in, not only when the band
        // changes. An item edited before the editor could check them still carries them, and
        // Apotheosis has been ignoring them all along -- showing them is what made the tab look
        // like it worked when it did not.
        state.gear(pruned(state, state.gear().rarity()));

        suggestions = searchAffixes(state);

        layoutRarity(screen, state, y, editable);
        layoutSockets(screen, state, editable);
        layoutAffixes(screen, state, y, editable);
    }

    /**
     * The rarity band, as a swatch grid.
     *
     * <p>Buttons rather than a cycling field, for the same reason the aura's patterns are:
     * the whole point of a rarity is the colour, and a colour is something you pick out of a
     * set at a glance. The band's own colour is drawn as a strip across the top of its button,
     * since the button itself is painted in the editor's accent.</p>
     */
    private void layoutRarity(EditorScreen screen, EditorState state, int top, boolean editable) {
        rarityCaptionY = top;
        rarityTop = top + CAPTION_H;

        List<String> ids = bandIds();
        rarityCellW = (leftWidth - (RARITY_COLUMNS - 1) * 3) / RARITY_COLUMNS;
        String current = state.gear().rarity();

        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            int bx = leftX + (i % RARITY_COLUMNS) * (rarityCellW + 3);
            int by = rarityTop + (i / RARITY_COLUMNS) * ROW_H;

            Component label = id.isEmpty()
                    ? Component.translatable("itemsmith.apotheosis.no_rarity")
                    : Component.literal(shortId(id));

            boolean picked = id.equals(current);
            SmithButton button = picked
                    ? SmithButton.accent(bx, by, rarityCellW, FIELD_H, label, () -> {})
                    : SmithButton.neutral(bx, by, rarityCellW, FIELD_H, label, () -> {
                        // Changing band changes which affixes apply, so the ones that no
                        // longer fit are dropped rather than left to be silently ignored.
                        state.gear(pruned(state, id));
                        screen.refreshLayout();
                    });
            button.enabled(editable);
            screen.addTabWidget(button);
            screen.addTip(bx, by, rarityCellW, FIELD_H, id.isEmpty()
                    ? translate("itemsmith.apotheosis.no_rarity.tip") : id);
        }
    }

    /**
     * The gear at a new rarity, minus the affixes that no longer belong.
     *
     * <p>Dropping them is the honest move. Apotheosis would ignore them anyway, and an affix
     * that is listed in the editor but does nothing in the world is exactly the confusion this
     * tab was rewritten to remove.</p>
     */
    private static ApotheosisGear pruned(EditorState state, String rarity) {
        ApotheosisGear gear = state.gear().withRarity(rarity);
        if (rarity.isEmpty() || gear.affixes().isEmpty()) return gear;

        List<String> fitting = ApotheosisCompat.affixesFor(state.original(), rarity);
        for (String id : List.copyOf(gear.affixes().keySet())) {
            if (!fitting.contains(id)) gear = gear.withoutAffix(id);
        }
        return gear;
    }

    /** How many gems the item takes. Zero is a real answer, so the field allows it. */
    private void layoutSockets(EditorScreen screen, EditorState state, boolean editable) {
        int rarityRows = (bandIds().size() + RARITY_COLUMNS - 1) / RARITY_COLUMNS;

        socketCaptionY = rarityTop + rarityRows * ROW_H + NOTE_H + GAP;
        socketRowY = socketCaptionY + CAPTION_H;

        int valueX = Metrics.valueX(leftX, leftWidth);
        int valueW = Metrics.valueWidth(leftWidth);

        SmithEditBox box = new SmithEditBox(screen.fontRef(), valueX, socketRowY, valueW,
                FIELD_H, Component.literal(""));
        box.setMaxLength(1);
        box.setValue(state.gear().setsSockets() ? String.valueOf(state.gear().sockets()) : "");
        box.setEditable(editable);
        box.setFilter(text -> text.matches("[0-" + ApotheosisGear.MAX_SOCKETS + "]?"));
        box.setResponder(text -> {
            // An empty field means the item says nothing about sockets, which is not the same
            // as saying it has none: a socketless item and an item with zero sockets read
            // differently in Apotheosis' own tooltip.
            Integer parsed = AppearanceTab.parseIntOrNull(text);
            state.gear(state.gear().withSockets(parsed == null ? -1 : parsed));
        });
        screen.addTabWidget(box);
        screen.addTip(leftX, socketRowY, leftWidth, FIELD_H,
                translate("itemsmith.apotheosis.sockets.tip"));

        socketNoteY = socketRowY + ROW_H;
    }

    /** What the item carries, then what can be added to it. */
    private void layoutAffixes(EditorScreen screen, EditorState state, int top, boolean editable) {
        affixCaptionY = top;
        chosenTop = top + CAPTION_H;

        boolean banded = !state.gear().rarity().isEmpty();
        List<String> ids = chosenIds(state);

        int removeW = Metrics.MINI;
        int sliderW = 54;
        int nameW = rightWidth - removeW - sliderW - 8;

        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            int rowY = chosenTop + i * ROW_H;
            float level = state.gear().affixes().getOrDefault(id, 0.0F);

            LevelSlider slider = new LevelSlider(rightX + nameW + 4, rowY, sliderW, FIELD_H,
                    ApotheosisGear.MIN_LEVEL, ApotheosisGear.MAX_LEVEL, level,
                    value -> state.gear(state.gear().withAffix(id, value)));
            slider.active = editable;
            screen.addTabWidget(slider);
            screen.addTip(rightX + nameW + 4, rowY, sliderW, FIELD_H,
                    translate("itemsmith.apotheosis.level.tip"));

            SmithButton remove = SmithButton.danger(
                    rightX + nameW + sliderW + 8, rowY, removeW, FIELD_H,
                    Component.literal("x"), () -> {
                        state.gear(state.gear().withoutAffix(id));
                        screen.refreshLayout();
                    });
            remove.enabled(editable);
            screen.addTabWidget(remove);

            screen.addTip(rightX, rowY, nameW, FIELD_H, id);
        }

        searchY = chosenTop + Math.max(1, ids.size()) * ROW_H + GAP;

        boolean full = ids.size() >= ApotheosisGear.MAX_AFFIXES;

        SmithEditBox search = new SmithEditBox(screen.fontRef(), rightX, searchY,
                rightWidth, FIELD_H, Component.literal(""));
        search.setMaxLength(48);
        search.setValue(affixFilter);
        search.setEditable(editable && banded && !full);
        search.setResponder(text -> {
            affixFilter = text;
            screen.refreshLayout();
        });
        screen.addTabWidget(search);

        suggestionTop = searchY + ROW_H;

        // One per row rather than two columns: the names Apotheosis gives are sentences, and
        // half a pane is not enough to read one in.
        for (int i = 0; i < suggestions.size(); i++) {
            String id = suggestions.get(i);
            int by = suggestionTop + i * ROW_H;

            SmithButton add = SmithButton.neutral(rightX, by, rightWidth, FIELD_H,
                    Component.literal(fit(screen, ApotheosisCompat.affixName(id), rightWidth - 8)),
                    () -> {
                        // Half strength, because a fresh affix at its maximum is the commonest
                        // way an event reward turns out stronger than anybody intended.
                        state.gear(state.gear().withAffix(id, 1.0F));
                        affixFilter = "";
                        screen.refreshLayout();
                    });
            add.enabled(editable && !full);
            screen.addTabWidget(add);
            screen.addTip(rightX, by, rightWidth, FIELD_H, id);
        }
    }

    // -- rendering -------------------------------------------------------------

    @Override
    public void renderContent(GuiGraphics g, Font font, EditorState state, int mouseX, int mouseY) {
        Theme.section(g, font, translate("itemsmith.apotheosis.rarity"),
                leftX, rarityCaptionY, leftWidth);

        drawBands(g, state);

        if (ApotheosisCompat.rarityIds().isEmpty()) {
            g.drawString(font, translate("itemsmith.apotheosis.not_loaded"),
                    leftX, rarityTop + 2, Theme.TEXT_MUTE, true);
        }

        Theme.section(g, font, translate("itemsmith.apotheosis.sockets"),
                leftX, socketCaptionY, leftWidth);
        g.drawString(font, translate("itemsmith.apotheosis.count"),
                leftX, socketRowY + 3, Theme.TEXT_DIM, true);

        Theme.section(g, font, translate("itemsmith.apotheosis.affixes"),
                rightX, affixCaptionY, rightWidth);

        drawChosen(g, font, state);
        drawFooter(g, font, state);
    }

    /** The rarity colours, as a strip across the top of each band's button. */
    private void drawBands(GuiGraphics g, EditorState state) {
        List<String> ids = bands;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            if (id.isEmpty()) continue;

            int bx = leftX + (i % RARITY_COLUMNS) * (rarityCellW + 3);
            int by = rarityTop + (i / RARITY_COLUMNS) * ROW_H;
            g.fill(bx, by, bx + rarityCellW, by + BAND_H,
                    0xFF000000 | ApotheosisCompat.rarityColour(id));
        }
    }

    private void drawChosen(GuiGraphics g, Font font, EditorState state) {
        List<String> ids = chosen;
        if (ids.isEmpty()) {
            String key = state.gear().rarity().isEmpty()
                    ? "itemsmith.apotheosis.needs_rarity"
                    : "itemsmith.apotheosis.no_affixes";
            g.drawString(font, translate(key), rightX, chosenTop + 3, Theme.TEXT_MUTE, true);
            return;
        }

        int nameW = rightWidth - Metrics.MINI - 54 - 8;
        for (int i = 0; i < ids.size(); i++) {
            g.drawString(font, fitTo(font, ApotheosisCompat.affixName(ids.get(i)), nameW - 2),
                    rightX, chosenTop + i * ROW_H + 3, Theme.TEXT, true);
        }
    }

    /** What the state of the right column means, said where it is being wondered about. */
    private void drawFooter(GuiGraphics g, Font font, EditorState state) {
        int noteY = suggestionTop + suggestions.size() * ROW_H;

        if (chosen.size() >= ApotheosisGear.MAX_AFFIXES) {
            g.drawString(font, translate("itemsmith.apotheosis.affix_limit"),
                    rightX, noteY, Theme.WARN, true);
            return;
        }
        if (state.gear().rarity().isEmpty()) {
            g.drawString(font, translate("itemsmith.apotheosis.needs_rarity"),
                    rightX, searchY + 3, Theme.TEXT_MUTE, true);
            return;
        }
        if (suggestions.isEmpty()) {
            String key = affixFilter.isBlank()
                    ? "itemsmith.apotheosis.none_fit"
                    : "itemsmith.apotheosis.no_match";
            g.drawString(font, translate(key), rightX, suggestionTop + 2, Theme.TEXT_MUTE, true);
        }
    }

    // -- words -------------------------------------------------------------------

    /** The part of an id worth reading in a cell: its path, spaced out. */
    private static String shortId(String id) {
        int colon = id.indexOf(':');
        String path = colon < 0 ? id : id.substring(colon + 1);
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    private static String fit(EditorScreen screen, String text, int width) {
        return fitTo(screen.fontRef(), text, width);
    }

    private static String fitTo(Font font, String text, int width) {
        if (font.width(text) <= width) return text;

        String cut = font.plainSubstrByWidth(text, Math.max(4, width - font.width("...")));
        return cut + "...";
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
