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
import com.itemsmith.compat.apotheosis.ApotheosisInfo;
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
 * The item as Apotheosis sees it: a rarity band, sockets with gems in them, affixes.
 *
 * <p>Only shown on a server that runs Apotheosis, which is what makes the tab honest. An
 * editor that offers a control doing nothing is worse than one that offers nothing: the staff
 * member sets a legendary rarity, hands out the item and finds out from the player.</p>
 *
 * <p>Laid out in the order the decisions are actually made. The rarity band runs across the
 * top because it gates everything under it -- Apotheosis will not look at an affix on an item
 * with no rarity. Beneath it the item's two halves: on the left what it carries, its sockets
 * and the gems in them, and on the right what it does, its affixes.</p>
 *
 * <p>Nothing here offers a choice Apotheosis would ignore. An affix is listed only when it
 * says that affix applies to this item at this band, a gem only when the gem has a bonus for
 * this kind of item, and both are dropped when the band changes underneath them. That is the
 * whole lesson of the first version, which listed everything, saved everything, and produced
 * nothing.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ApotheosisTab implements EditorTab {

    private static final int FIELD_H = Metrics.FIELD;
    private static final int ROW_H = Metrics.ROW;
    private static final int CAPTION_H = Metrics.CAPTION;
    private static final int NOTE_H = Metrics.NOTE;
    private static final int GAP = Metrics.GAP;

    /** The rarity strip runs the full width, so a pack's whole ladder fits in one row. */
    private static final int BAND_COLUMNS = 6;

    /** How many suggestions either picker offers at once. Past this, refine the search. */
    private static final int SUGGESTION_LIMIT = 12;

    /** The stripe of rarity colour across the top of each band button. */
    private static final int BAND_STRIPE = 2;

    private static final int PURITY_W = 58;
    private static final int SLIDER_W = 54;

    private String affixFilter = "";
    private String gemFilter = "";

    private int fullWidth;
    private int leftX;
    private int rightX;
    private int leftWidth;
    private int rightWidth;

    private int bandCaptionY;
    private int bandTop;
    private int bandCellW;
    private int bandRows;

    private int socketCaptionY;
    private int socketRowY;
    private int slotTop;
    private int gemSearchY;
    private int gemTop;
    private int durabilityCaptionY;
    private int durabilityRowY;

    private int affixCaptionY;
    private int chosenTop;
    private int affixSearchY;
    private int affixTop;

    private List<String> bands = List.of();
    private List<String> chosenAffixes = List.of();
    private List<String> affixChoices = List.of();
    private List<String> gemChoices = List.of();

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
        ApotheosisGear gear = state.gear();
        int rows = (bandIds().size() + BAND_COLUMNS - 1) / BAND_COLUMNS;

        int left = CAPTION_H + ROW_H
                + Math.max(Math.max(gear.sockets(), 0), 1) * ROW_H
                + (gear.freeSockets() > 0 ? ROW_H + gemChoices.size() * ROW_H : 0)
                + GAP + CAPTION_H + ROW_H;

        int right = CAPTION_H
                + Math.max(1, chosenAffixes.size()) * ROW_H + GAP
                + ROW_H + affixChoices.size() * ROW_H + NOTE_H;

        return CAPTION_H + rows * ROW_H + NOTE_H + GAP + Math.max(left, right);
    }

    // -- the lists the tab is built from --------------------------------------

    /** The rarity buttons: "no rarity" first, then whatever the pack loaded. */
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

    /**
     * Affixes that fit this item at this band, minus the ones already on it.
     *
     * <p>Searched on the name Apotheosis gives as well as on the id, because the name is what
     * the list shows and therefore what somebody will type.</p>
     */
    private List<String> searchAffixes(EditorState state) {
        String rarity = state.gear().rarity();
        if (rarity.isEmpty()) return List.of();

        Map<String, Float> already = state.gear().affixes();
        return matching(ApotheosisCompat.affixesFor(state.original(), rarity), affixFilter,
                already::containsKey, ApotheosisCompat::affixName);
    }

    /** Gems with a bonus for this kind of item. The same gem may sit in several sockets. */
    private List<String> searchGems(EditorState state) {
        if (state.gear().freeSockets() <= 0) return List.of();

        return matching(ApotheosisCompat.gemsFor(state.original()), gemFilter,
                id -> false, ApotheosisCompat::gemName);
    }

    /** The shape both pickers share: skip what is taken, match id or name, stop at a dozen. */
    private static List<String> matching(List<String> ids, String filter,
                                         java.util.function.Predicate<String> taken,
                                         java.util.function.Function<String, String> namer) {
        String needle = filter.toLowerCase(Locale.ROOT).trim();

        List<String> found = new ArrayList<>();
        for (String id : ids) {
            if (taken.test(id)) continue;
            if (!needle.isEmpty()
                    && !id.toLowerCase(Locale.ROOT).contains(needle)
                    && !namer.apply(id).toLowerCase(Locale.ROOT).contains(needle)) {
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

        fullWidth = width;
        leftWidth = (width - GAP) / 2;
        rightWidth = width - GAP - leftWidth;
        leftX = x;
        rightX = x + leftWidth + GAP;

        // Affixes and gems that no longer fit are dropped on the way in, not only when the
        // band changes. An item edited before the editor could check them still carries them,
        // and Apotheosis has been ignoring them all along.
        if (editable && !ApotheosisCompat.rarityIds().isEmpty()) {
            state.gear(pruned(state, state.gear().rarity()));
        }

        chosenAffixes = List.copyOf(state.gear().affixes().keySet());
        affixChoices = searchAffixes(state);
        gemChoices = searchGems(state);

        layoutBands(screen, state, y, editable);

        int columnsTop = bandTop + bandRows * ROW_H + NOTE_H + GAP;
        layoutSockets(screen, state, columnsTop, editable);
        layoutAffixes(screen, state, columnsTop, editable);
    }

    /**
     * The rarity ladder, across the top.
     *
     * <p>Buttons rather than a cycling field, for the same reason the aura's patterns are: the
     * whole point of a rarity is the colour, and a colour is something you pick out of a set at
     * a glance. The band's own colour is a stripe across the top of its button, since the
     * button itself is painted in the editor's accent.</p>
     */
    private void layoutBands(EditorScreen screen, EditorState state, int top, boolean editable) {
        bandCaptionY = top;
        bandTop = top + CAPTION_H;

        List<String> ids = bandIds();
        bandRows = (ids.size() + BAND_COLUMNS - 1) / BAND_COLUMNS;
        bandCellW = (fullWidth - (BAND_COLUMNS - 1) * 3) / BAND_COLUMNS;

        String current = state.gear().rarity();

        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            int bx = leftX + (i % BAND_COLUMNS) * (bandCellW + 3);
            int by = bandTop + (i / BAND_COLUMNS) * ROW_H;

            Component label = id.isEmpty()
                    ? Component.translatable("itemsmith.apotheosis.no_rarity")
                    : Component.literal(shortId(id));

            SmithButton button = id.equals(current)
                    ? SmithButton.accent(bx, by, bandCellW, FIELD_H, label, () -> {})
                    : SmithButton.neutral(bx, by, bandCellW, FIELD_H, label, () -> {
                        state.gear(pruned(state, id));
                        screen.refreshLayout();
                    });
            button.enabled(editable);
            screen.addTabWidget(button);
            screen.addTip(bx, by, bandCellW, FIELD_H, id.isEmpty()
                    ? translate("itemsmith.apotheosis.no_rarity.tip") : id);
        }
    }

    /**
     * The gear at a band, minus whatever no longer belongs on it.
     *
     * <p>Dropping them is the honest move. Apotheosis would ignore them anyway, and something
     * listed in the editor that does nothing in the world is exactly the confusion this tab
     * was rewritten to remove.</p>
     */
    private static ApotheosisGear pruned(EditorState state, String rarity) {
        ApotheosisGear gear = state.gear().withRarity(rarity);

        if (!rarity.isEmpty() && !gear.affixes().isEmpty()) {
            List<String> fitting = ApotheosisCompat.affixesFor(state.original(), rarity);
            for (String id : List.copyOf(gear.affixes().keySet())) {
                if (!fitting.contains(id)) gear = gear.withoutAffix(id);
            }
        }

        if (!gear.gems().isEmpty()) {
            List<String> fitting = ApotheosisCompat.gemsFor(state.original());
            for (int i = gear.gems().size() - 1; i >= 0; i--) {
                if (!fitting.contains(gear.gems().get(i).gem())) {
                    gear = gear.withGemAt(i, null, null);
                }
            }
        }
        return gear;
    }

    /** How many sockets, what is in them, and what else could go in. */
    private void layoutSockets(EditorScreen screen, EditorState state, int top, boolean editable) {
        socketCaptionY = top;
        socketRowY = top + CAPTION_H;

        ApotheosisGear gear = state.gear();

        int valueX = Metrics.valueX(leftX, leftWidth);
        int valueW = Metrics.valueWidth(leftWidth);

        SmithEditBox count = new SmithEditBox(screen.fontRef(), valueX, socketRowY, valueW,
                FIELD_H, Component.literal(""));
        count.setMaxLength(1);
        count.setValue(gear.setsSockets() ? String.valueOf(gear.sockets()) : "");
        count.setEditable(editable);
        count.setFilter(text -> text.matches("[0-" + ApotheosisGear.MAX_SOCKETS + "]?"));
        count.setResponder(text -> {
            // An empty field means the item says nothing about sockets, which is not the same
            // as saying it has none: a socketless item and an item with zero sockets read
            // differently in Apotheosis' own tooltip.
            Integer parsed = AppearanceTab.parseIntOrNull(text);
            state.gear(state.gear().withSockets(parsed == null ? -1 : parsed));
            screen.refreshLayout();
        });
        screen.addTabWidget(count);
        screen.addTip(leftX, socketRowY, leftWidth, FIELD_H,
                translate("itemsmith.apotheosis.sockets.tip"));

        slotTop = socketRowY + ROW_H;
        layoutSlots(screen, state, editable);
        layoutGemPicker(screen, state, editable);
        layoutDurability(screen, state, editable);
    }

    /** One row per filled socket: what is in it, at what purity, and a way to empty it. */
    private void layoutSlots(EditorScreen screen, EditorState state, boolean editable) {
        List<ApotheosisGear.Socketed> gems = state.gear().gems();
        List<String> purities = ApotheosisCompat.purities();

        int removeW = Metrics.MINI;
        int nameW = leftWidth - removeW - PURITY_W - 8;

        for (int i = 0; i < gems.size(); i++) {
            int socket = i;
            ApotheosisGear.Socketed socketed = gems.get(i);
            int rowY = slotTop + i * ROW_H;

            // The purity cycles in place. Six values, each one word, is a thing you step
            // through rather than pick out of a list.
            int at = Math.max(0, purities.indexOf(socketed.purity()));
            String next = purities.get((at + 1) % purities.size());

            SmithButton purity = SmithButton.neutral(leftX + nameW + 4, rowY, PURITY_W, FIELD_H,
                    Component.literal(pretty(socketed.purity())),
                    () -> {
                        state.gear(state.gear().withGemAt(socket, socketed.gem(), next));
                        screen.refreshLayout();
                    });
            purity.enabled(editable);
            screen.addTabWidget(purity);
            screen.addTip(leftX + nameW + 4, rowY, PURITY_W, FIELD_H,
                    translate("itemsmith.apotheosis.purity.tip"));

            SmithButton remove = SmithButton.danger(leftX + nameW + PURITY_W + 8, rowY,
                    removeW, FIELD_H, Component.literal("x"),
                    () -> {
                        state.gear(state.gear().withGemAt(socket, null, null));
                        screen.refreshLayout();
                    });
            remove.enabled(editable);
            screen.addTabWidget(remove);

            screen.addTip(leftX, rowY, nameW, FIELD_H,
                    ApotheosisInfo.gem(socketed.gem(), socketed.purity()));
        }
    }

    /** The gems that could go in a free socket, searched by name. */
    private void layoutGemPicker(EditorScreen screen, EditorState state, boolean editable) {
        ApotheosisGear gear = state.gear();
        gemSearchY = slotTop + Math.max(Math.max(gear.sockets(), 0), 1) * ROW_H;

        if (gear.freeSockets() <= 0) {
            gemTop = gemSearchY;
            return;
        }

        SmithEditBox search = new SmithEditBox(screen.fontRef(), leftX, gemSearchY,
                leftWidth, FIELD_H, Component.literal(""));
        search.setMaxLength(48);
        search.setValue(gemFilter);
        search.setEditable(editable);
        search.setResponder(text -> {
            gemFilter = text;
            screen.refreshLayout();
        });
        screen.addTabWidget(search);

        gemTop = gemSearchY + ROW_H;

        for (int i = 0; i < gemChoices.size(); i++) {
            String id = gemChoices.get(i);
            int by = gemTop + i * ROW_H;

            SmithButton add = SmithButton.neutral(leftX, by, leftWidth, FIELD_H,
                    Component.literal(fit(screen, ApotheosisCompat.gemName(id), leftWidth - 8)),
                    () -> {
                        state.gear(state.gear().withGem(id, ApotheosisGear.DEFAULT_PURITY));
                        gemFilter = "";
                        screen.refreshLayout();
                    });
            add.enabled(editable);
            screen.addTabWidget(add);
            screen.addTip(leftX, by, leftWidth, FIELD_H,
                    ApotheosisInfo.gem(id, ApotheosisGear.DEFAULT_PURITY));
        }
    }

    /** How much longer the item lasts than its own kind, as a percentage on top. */
    private void layoutDurability(EditorScreen screen, EditorState state, boolean editable) {
        durabilityCaptionY = gemTop + gemChoices.size() * ROW_H + GAP;
        durabilityRowY = durabilityCaptionY + CAPTION_H;

        int valueX = Metrics.valueX(leftX, leftWidth);
        int valueW = Metrics.valueWidth(leftWidth);

        SmithEditBox box = new SmithEditBox(screen.fontRef(), valueX, durabilityRowY, valueW,
                FIELD_H, Component.literal(""));
        box.setMaxLength(3);
        box.setValue(state.gear().durability() <= 0.0F ? ""
                : String.valueOf(Math.round(state.gear().durability() * 100)));
        box.setEditable(editable);
        box.setFilter(text -> text.matches("\\d{0,3}"));
        box.setResponder(text -> {
            // Written as a percentage because that is how Apotheosis says it in the tooltip,
            // and kept as the fraction that mod actually stores.
            Integer percent = AppearanceTab.parseIntOrNull(text);
            float bonus = percent == null ? 0.0F : percent / 100.0F;
            state.gear(state.gear().withDurability(
                    Math.min(ApotheosisGear.MAX_DURABILITY, Math.max(0.0F, bonus))));
        });
        screen.addTabWidget(box);
        screen.addTip(leftX, durabilityRowY, leftWidth, FIELD_H,
                translate("itemsmith.apotheosis.durability.tip"));
    }

    /** What the item carries, then what can be added to it. */
    private void layoutAffixes(EditorScreen screen, EditorState state, int top, boolean editable) {
        affixCaptionY = top;
        chosenTop = top + CAPTION_H;

        boolean banded = !state.gear().rarity().isEmpty();
        List<String> ids = chosenAffixes;

        int removeW = Metrics.MINI;
        int nameW = rightWidth - removeW - SLIDER_W - 8;

        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            int rowY = chosenTop + i * ROW_H;
            float level = state.gear().affixes().getOrDefault(id, 0.0F);

            LevelSlider slider = new LevelSlider(rightX + nameW + 4, rowY, SLIDER_W, FIELD_H,
                    ApotheosisGear.MIN_LEVEL, ApotheosisGear.MAX_LEVEL, level,
                    value -> state.gear(state.gear().withAffix(id, value)));
            slider.active = editable;
            screen.addTabWidget(slider);
            screen.addTip(rightX + nameW + 4, rowY, SLIDER_W, FIELD_H,
                    translate("itemsmith.apotheosis.level.tip"));

            SmithButton remove = SmithButton.danger(rightX + nameW + SLIDER_W + 8, rowY,
                    removeW, FIELD_H, Component.literal("x"),
                    () -> {
                        state.gear(state.gear().withoutAffix(id));
                        screen.refreshLayout();
                    });
            remove.enabled(editable);
            screen.addTabWidget(remove);

            screen.addTip(rightX, rowY, nameW, FIELD_H,
                    ApotheosisInfo.affix(id, level, state.gear().rarity(), state.original()));
        }

        affixSearchY = chosenTop + Math.max(1, ids.size()) * ROW_H + GAP;
        boolean full = ids.size() >= ApotheosisGear.MAX_AFFIXES;

        SmithEditBox search = new SmithEditBox(screen.fontRef(), rightX, affixSearchY,
                rightWidth, FIELD_H, Component.literal(""));
        search.setMaxLength(48);
        search.setValue(affixFilter);
        search.setEditable(editable && banded && !full);
        search.setResponder(text -> {
            affixFilter = text;
            screen.refreshLayout();
        });
        screen.addTabWidget(search);

        affixTop = affixSearchY + ROW_H;

        // One per row rather than in columns: the names Apotheosis gives are sentences, and
        // half a pane is not enough to read one in.
        for (int i = 0; i < affixChoices.size(); i++) {
            String id = affixChoices.get(i);
            int by = affixTop + i * ROW_H;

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
            screen.addTip(rightX, by, rightWidth, FIELD_H,
                    ApotheosisInfo.affix(id, 1.0F, state.gear().rarity(), state.original()));
        }
    }

    // -- rendering -------------------------------------------------------------

    @Override
    public void renderContent(GuiGraphics g, Font font, EditorState state, int mouseX, int mouseY) {
        Theme.section(g, font, translate("itemsmith.apotheosis.rarity"),
                leftX, bandCaptionY, fullWidth);
        drawBandStripes(g);

        if (ApotheosisCompat.rarityIds().isEmpty()) {
            g.drawString(font, translate("itemsmith.apotheosis.not_loaded"),
                    leftX, bandTop + 2, Theme.TEXT_MUTE, true);
        }

        Theme.section(g, font, translate("itemsmith.apotheosis.sockets"),
                leftX, socketCaptionY, leftWidth);
        g.drawString(font, translate("itemsmith.apotheosis.count"),
                leftX, socketRowY + 3, Theme.TEXT_DIM, true);

        drawSlots(g, font, state);

        Theme.section(g, font, translate("itemsmith.apotheosis.durability"),
                leftX, durabilityCaptionY, leftWidth);
        g.drawString(font, translate("itemsmith.apotheosis.percent"),
                leftX, durabilityRowY + 3, Theme.TEXT_DIM, true);

        Theme.section(g, font, translate("itemsmith.apotheosis.affixes"),
                rightX, affixCaptionY, rightWidth);
        drawChosenAffixes(g, font, state);
        drawAffixFooter(g, font, state);
    }

    /** The rarity colours, as a stripe across the top of each band's button. */
    private void drawBandStripes(GuiGraphics g) {
        for (int i = 0; i < bands.size(); i++) {
            String id = bands.get(i);
            if (id.isEmpty()) continue;

            int bx = leftX + (i % BAND_COLUMNS) * (bandCellW + 3);
            int by = bandTop + (i / BAND_COLUMNS) * ROW_H;
            g.fill(bx, by, bx + bandCellW, by + BAND_STRIPE,
                    0xFF000000 | ApotheosisCompat.rarityColour(id));
        }
    }

    /** The gem in each socket, and the empty ones under them. */
    private void drawSlots(GuiGraphics g, Font font, EditorState state) {
        ApotheosisGear gear = state.gear();
        int nameW = leftWidth - Metrics.MINI - PURITY_W - 8;

        List<ApotheosisGear.Socketed> gems = gear.gems();
        for (int i = 0; i < gems.size(); i++) {
            g.drawString(font, fitTo(font, ApotheosisCompat.gemName(gems.get(i).gem()), nameW - 2),
                    leftX, slotTop + i * ROW_H + 3, Theme.TEXT, true);
        }

        if (!gear.setsSockets()) {
            g.drawString(font, fitTo(font, translate("itemsmith.apotheosis.no_sockets"), leftWidth),
                    leftX, slotTop + 3, Theme.TEXT_MUTE, true);
            return;
        }

        // An empty socket is drawn rather than left blank, so the count is something you can
        // see rather than something you have to remember.
        for (int i = gems.size(); i < gear.sockets(); i++) {
            int rowY = slotTop + i * ROW_H;
            Theme.outline(g, leftX, rowY, leftWidth, FIELD_H, Theme.LINE);
            g.drawString(font, translate("itemsmith.apotheosis.empty_socket"),
                    leftX + 4, rowY + 3, Theme.TEXT_MUTE, true);
        }

        if (gear.sockets() == 0) {
            g.drawString(font, translate("itemsmith.apotheosis.zero_sockets"),
                    leftX, slotTop + 3, Theme.TEXT_MUTE, true);
        }
    }

    private void drawChosenAffixes(GuiGraphics g, Font font, EditorState state) {
        if (chosenAffixes.isEmpty()) {
            String key = state.gear().rarity().isEmpty()
                    ? "itemsmith.apotheosis.needs_rarity"
                    : "itemsmith.apotheosis.no_affixes";
            g.drawString(font, translate(key), rightX, chosenTop + 3, Theme.TEXT_MUTE, true);
            return;
        }

        int nameW = rightWidth - Metrics.MINI - SLIDER_W - 8;
        for (int i = 0; i < chosenAffixes.size(); i++) {
            g.drawString(font,
                    fitTo(font, ApotheosisCompat.affixName(chosenAffixes.get(i)), nameW - 2),
                    rightX, chosenTop + i * ROW_H + 3, Theme.TEXT, true);
        }
    }

    /** What the state of the affix column means, said where it is being wondered about. */
    private void drawAffixFooter(GuiGraphics g, Font font, EditorState state) {
        if (chosenAffixes.size() >= ApotheosisGear.MAX_AFFIXES) {
            g.drawString(font, translate("itemsmith.apotheosis.affix_limit"),
                    rightX, affixTop, Theme.WARN, true);
            return;
        }
        if (state.gear().rarity().isEmpty()) {
            g.drawString(font, translate("itemsmith.apotheosis.needs_rarity"),
                    rightX, affixSearchY + 3, Theme.TEXT_MUTE, true);
            return;
        }
        if (affixChoices.isEmpty()) {
            String key = affixFilter.isBlank()
                    ? "itemsmith.apotheosis.none_fit"
                    : "itemsmith.apotheosis.no_match";
            g.drawString(font, fitTo(font, translate(key), rightWidth), rightX, affixTop + 2,
                    Theme.TEXT_MUTE, true);
        }
    }

    // -- words -------------------------------------------------------------------

    /** The part of an id worth reading in a cell: its last path segment. */
    private static String shortId(String id) {
        int colon = id.indexOf(':');
        String path = colon < 0 ? id : id.substring(colon + 1);
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    /** A constant name as a word: {@code FLAWLESS} becomes {@code Flawless}. */
    private static String pretty(String constant) {
        if (constant == null || constant.isEmpty()) return "";
        return constant.charAt(0) + constant.substring(1).toLowerCase(Locale.ROOT);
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
