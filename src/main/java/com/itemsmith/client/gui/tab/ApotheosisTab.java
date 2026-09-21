package com.itemsmith.client.gui.tab;

import com.itemsmith.client.gui.EditorScreen;
import com.itemsmith.client.gui.EditorTab;
import com.itemsmith.client.gui.Metrics;
import com.itemsmith.client.gui.Theme;
import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.gui.widget.SmithEditBox;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.compat.apotheosis.ApotheosisCompat;
import com.itemsmith.compat.apotheosis.ApotheosisGear;
import com.itemsmith.permission.PermissionNodes;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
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
 * <p>Laid out as two decisions rather than three. On the left the band and the sockets, which
 * are one choice each and read as the item's class. On the right the affixes, which is a list
 * you build: what the item already has at the top, what you can add underneath, filtered,
 * because a pack this size loads several hundred of them.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ApotheosisTab implements EditorTab {

    private static final int FIELD_H = Metrics.FIELD;
    private static final int ROW_H = Metrics.ROW;
    private static final int CAPTION_H = Metrics.CAPTION;
    private static final int GAP = Metrics.GAP;

    /** Rarities are few and each is a colour: three to a row reads as a palette. */
    private static final int RARITY_COLUMNS = 3;

    /** How many affixes the search offers at once. Past this, refine the search. */
    private static final int SUGGESTION_LIMIT = 24;
    private static final int SUGGESTION_COLUMNS = 2;

    private static final int SWATCH = 8;

    private String affixFilter = "";

    private int leftX;
    private int rightX;
    private int leftWidth;
    private int rightWidth;

    private int rarityCaptionY;
    private int rarityTop;
    private int socketCaptionY;
    private int socketRowY;
    private int noteY;

    private int affixCaptionY;
    private int chosenTop;
    private int searchY;
    private int suggestionTop;

    private List<String> rarities = List.of();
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
        int rarityRows = (rarityIds().size() + 1 + RARITY_COLUMNS - 1) / RARITY_COLUMNS;

        int left = CAPTION_H + rarityRows * ROW_H + GAP
                + CAPTION_H + ROW_H + Metrics.NOTE * 2;

        int suggestionRows =
                (suggestionIds().size() + SUGGESTION_COLUMNS - 1) / SUGGESTION_COLUMNS;
        int right = CAPTION_H + chosenIds(state).size() * ROW_H + GAP
                + ROW_H + suggestionRows * ROW_H;

        return Math.max(left, right);
    }

    // -- the lists the tab is built from --------------------------------------

    private List<String> rarityIds() {
        if (rarities.isEmpty()) rarities = ApotheosisCompat.rarityIds();
        return rarities;
    }

    private List<String> chosenIds(EditorState state) {
        chosen = List.copyOf(state.gear().affixes().keySet());
        return chosen;
    }

    /**
     * Affixes matching the search, minus the ones already on the item.
     *
     * <p>Filtered on the short name as well as the full id, because nobody searching for a
     * sharpening affix types the namespace first.</p>
     */
    private List<String> suggestionIds() {
        return suggestions;
    }

    private List<String> searchAffixes(EditorState state) {
        String needle = affixFilter.toLowerCase(Locale.ROOT).trim();
        Map<String, Float> already = state.gear().affixes();

        List<String> found = new ArrayList<>();
        for (String id : ApotheosisCompat.affixIds()) {
            if (already.containsKey(id)) continue;
            if (!needle.isEmpty() && !id.toLowerCase(Locale.ROOT).contains(needle)) continue;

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
     * set at a glance.</p>
     */
    private void layoutRarity(EditorScreen screen, EditorState state, int top, boolean editable) {
        rarityCaptionY = top;
        rarityTop = top + CAPTION_H;

        List<String> ids = new ArrayList<>();
        ids.add("");
        ids.addAll(rarityIds());

        int cellW = (leftWidth - (RARITY_COLUMNS - 1) * 3) / RARITY_COLUMNS;
        String current = state.gear().rarity();

        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            int bx = leftX + (i % RARITY_COLUMNS) * (cellW + 3);
            int by = rarityTop + (i / RARITY_COLUMNS) * ROW_H;

            Component label = id.isEmpty()
                    ? Component.translatable("itemsmith.apotheosis.no_rarity")
                    : Component.literal(shortId(id));

            boolean picked = id.equals(current);
            SmithButton button = picked
                    ? SmithButton.accent(bx, by, cellW, FIELD_H, label, () -> {})
                    : SmithButton.neutral(bx, by, cellW, FIELD_H, label, () -> {
                        state.gear(state.gear().withRarity(id));
                        screen.refreshLayout();
                    });
            button.enabled(editable);
            screen.addTabWidget(button);
            if (!id.isEmpty()) screen.addTip(bx, by, cellW, FIELD_H, id);
        }
    }

    /** How many gems the item takes. Zero is a real answer, so the field allows it. */
    private void layoutSockets(EditorScreen screen, EditorState state, boolean editable) {
        int rarityRows = (rarityIds().size() + 1 + RARITY_COLUMNS - 1) / RARITY_COLUMNS;

        socketCaptionY = rarityTop + rarityRows * ROW_H + GAP;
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
                Component.translatable("itemsmith.apotheosis.sockets.tip").getString());

        noteY = socketRowY + ROW_H;
    }

    /** What the item carries, then what can be added to it. */
    private void layoutAffixes(EditorScreen screen, EditorState state, int top, boolean editable) {
        affixCaptionY = top;
        chosenTop = top + CAPTION_H;

        List<String> ids = chosenIds(state);
        int removeW = Metrics.MINI;
        int levelW = 30;
        int nameW = rightWidth - removeW - levelW - 8;

        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            int rowY = chosenTop + i * ROW_H;
            float level = state.gear().affixes().getOrDefault(id, 0.0F);

            SmithEditBox box = new SmithEditBox(screen.fontRef(), rightX + nameW + 4, rowY,
                    levelW, FIELD_H, Component.literal(""));
            box.setMaxLength(4);
            box.setValue(String.format(Locale.ROOT, "%.2f", level));
            box.setEditable(editable);
            box.setFilter(text -> text.matches("[0-2]?(\\.\\d{0,2})?"));
            box.setResponder(text -> {
                try {
                    if (text.isBlank()) return;
                    float parsed = Float.parseFloat(text);
                    if (parsed < ApotheosisGear.MIN_LEVEL || parsed > ApotheosisGear.MAX_LEVEL) {
                        return;
                    }
                    state.gear(state.gear().withAffix(id, parsed));
                } catch (NumberFormatException ignored) {
                    // A lone "." slips past the filter; the old value simply stands.
                }
            });
            screen.addTabWidget(box);

            SmithButton remove = SmithButton.danger(
                    rightX + nameW + levelW + 8, rowY, removeW, FIELD_H,
                    Component.literal("x"), () -> {
                        state.gear(state.gear().withoutAffix(id));
                        screen.refreshLayout();
                    });
            remove.enabled(editable);
            screen.addTabWidget(remove);

            screen.addTip(rightX, rowY, nameW, FIELD_H, id);
        }

        searchY = chosenTop + ids.size() * ROW_H + GAP;

        SmithEditBox search = new SmithEditBox(screen.fontRef(), rightX, searchY,
                rightWidth, FIELD_H, Component.literal(""));
        search.setMaxLength(48);
        search.setValue(affixFilter);
        search.setEditable(editable);
        search.setResponder(text -> {
            affixFilter = text;
            screen.refreshLayout();
        });
        screen.addTabWidget(search);

        suggestionTop = searchY + ROW_H;

        boolean full = ids.size() >= ApotheosisGear.MAX_AFFIXES;
        int cellW = (rightWidth - (SUGGESTION_COLUMNS - 1) * 3) / SUGGESTION_COLUMNS;

        List<String> found = suggestionIds();
        for (int i = 0; i < found.size(); i++) {
            String id = found.get(i);
            int bx = rightX + (i % SUGGESTION_COLUMNS) * (cellW + 3);
            int by = suggestionTop + (i / SUGGESTION_COLUMNS) * ROW_H;

            SmithButton add = SmithButton.neutral(bx, by, cellW, FIELD_H,
                    Component.literal(shortId(id)), () -> {
                        // Half strength, because a fresh affix at its maximum is the commonest
                        // way an event reward turns out stronger than anybody intended.
                        state.gear(state.gear().withAffix(id, 0.5F));
                        screen.refreshLayout();
                    });
            add.enabled(editable && !full);
            screen.addTabWidget(add);
            screen.addTip(bx, by, cellW, FIELD_H, id);
        }
    }

    // -- rendering -------------------------------------------------------------

    @Override
    public void renderContent(GuiGraphics g, Font font, EditorState state, int mouseX, int mouseY) {
        Theme.section(g, font, translate("itemsmith.apotheosis.rarity"),
                leftX, rarityCaptionY, leftWidth);

        // A swatch on the chosen band, since the button itself carries the accent colour
        // rather than the rarity's own.
        String current = state.gear().rarity();
        if (!current.isEmpty()) {
            int colour = 0xFF000000 | ApotheosisCompat.rarityColour(current);
            g.fill(leftX, noteY + 2, leftX + SWATCH, noteY + 2 + SWATCH, colour);
            g.drawString(font, current, leftX + SWATCH + 4, noteY + 3, Theme.TEXT_DIM, true);
        }

        Theme.section(g, font, translate("itemsmith.apotheosis.sockets"),
                leftX, socketCaptionY, leftWidth);
        g.drawString(font, translate("itemsmith.apotheosis.count"),
                leftX, socketRowY + 3, Theme.TEXT_DIM, true);

        if (rarityIds().isEmpty()) {
            g.drawString(font, translate("itemsmith.apotheosis.not_loaded"),
                    leftX, rarityTop + 2, Theme.TEXT_MUTE, true);
        }

        Theme.section(g, font, translate("itemsmith.apotheosis.affixes"),
                rightX, affixCaptionY, rightWidth);

        List<String> ids = chosen;
        for (int i = 0; i < ids.size(); i++) {
            g.drawString(font, shortId(ids.get(i)), rightX, chosenTop + i * ROW_H + 3,
                    Theme.TEXT, true);
        }

        if (ids.isEmpty()) {
            g.drawString(font, translate("itemsmith.apotheosis.no_affixes"),
                    rightX, chosenTop + 2, Theme.TEXT_MUTE, true);
        }

        if (ids.size() >= ApotheosisGear.MAX_AFFIXES) {
            g.drawString(font, translate("itemsmith.apotheosis.affix_limit"),
                    rightX, searchY - Metrics.NOTE, Theme.WARN, true);
        }

        if (suggestions.isEmpty() && !affixFilter.isBlank()) {
            g.drawString(font, translate("itemsmith.apotheosis.no_match"),
                    rightX, suggestionTop + 2, Theme.TEXT_MUTE, true);
        }
    }

    /** The part of an id worth reading in a cell: its path, spaced out. */
    private static String shortId(String id) {
        int colon = id.indexOf(':');
        String path = colon < 0 ? id : id.substring(colon + 1);
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
