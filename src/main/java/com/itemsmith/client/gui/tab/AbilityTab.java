package com.itemsmith.client.gui.tab;

import com.itemsmith.ability.Ability;
import com.itemsmith.ability.AbilityPhrase;
import com.itemsmith.ability.Action;
import com.itemsmith.ability.ActionStep;
import com.itemsmith.ability.Shape;
import com.itemsmith.ability.Trigger;
import com.itemsmith.ability.Tuning;
import com.itemsmith.client.gui.EditorScreen;
import com.itemsmith.client.gui.EditorTab;
import com.itemsmith.client.gui.Metrics;
import com.itemsmith.client.gui.Theme;
import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.gui.widget.SmithEditBox;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.permission.PermissionNodes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The ability composer: one row per element, every number editable in place.
 *
 * <p>Three earlier versions failed for the same reason, which was not the choice of form: the
 * parameters lived on a second row and the explanations on a third, so a two-action ability
 * filled the window and nothing could be changed without first selecting it. This is a tool a
 * staff member uses fifty times an evening; what it owes them is directness, not novelty.</p>
 *
 * <p>So: the whole ability fits in a handful of full-width rows, each action carrying its own
 * numbers beside its name. Nothing to select, nothing to inspect, no panel that swaps out. The
 * catalogue opens only when something is actually being chosen -- the one genuinely modal
 * moment -- and it carries a search box, because that is how anyone doing this repeatedly
 * finds "Explosion" fastest.</p>
 *
 * <p>The sentence stayed, but as <em>output</em>: a summary you read at the bottom, not a
 * form you fill at the top.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class AbilityTab implements EditorTab {

    private static final int FIELD_H = Metrics.FIELD;
    private static final int ROW_H = Metrics.ROW;
    private static final int CHIP_H = 15;
    private static final int MINI = Metrics.MINI;
    private static final int CAPTION_H = Metrics.CAPTION;
    private static final int NOTE_H = Metrics.NOTE;
    private static final int GAP = Metrics.GAP;

    /** Width reserved for one inline parameter box. */
    private static final int PARAM_W = 52;

    /** What the catalogue is currently choosing, if it is open at all. */
    private enum Picking { NONE, TRIGGER, SHAPE, ACTION, TUNING }

    private Picking picking = Picking.NONE;
    private int pickSlot = -1;
    private String search = "";
    private int selected;

    private int originX;
    private int contentWidth;
    private int paneTop;
    private int paneBottom;
    private int plainWordsTop;

    private record Text(String value, int x, int y, int color, boolean rule, int width) {}

    private final List<Text> texts = new ArrayList<>();

    @Override
    public String labelKey() {
        return "itemsmith.ui.tab.abilities";
    }

    @Override
    public String requiredNode() {
        return PermissionNodes.ABILITIES;
    }

    @Override
    public int requiredHeight(EditorState state, int width) {
        if (picking != Picking.NONE) return catalogueHeight(width);

        Ability ability = current(state);
        int height = CAPTION_H + ROW_H + GAP;
        if (ability == null) return height + ROW_H;

        height += ROW_H + GAP;
        height += CAPTION_H + Math.max(1, ability.actions().size()) * ROW_H + FIELD_H + GAP;
        height += CAPTION_H + tuningRows(ability, width) * ROW_H + GAP;
        height += NOTE_H;
        // The sentences underneath, one per ability, plus their caption.
        height += GAP + CAPTION_H + Math.max(1, state.abilities().size()) * (NOTE_H + 1);
        return height;
    }

    private int catalogueHeight(int width) {
        int entries = switch (picking) {
            case TRIGGER -> Trigger.values().length;
            case SHAPE -> Shape.values().length;
            case ACTION -> Action.values().length;
            case TUNING -> Tuning.values().length;
            case NONE -> 0;
        };
        int columns = width >= 260 ? 2 : 1;
        return CAPTION_H + FIELD_H + GAP
                + ((entries + columns - 1) / columns) * (CHIP_H + NOTE_H + 2) + FIELD_H + GAP;
    }

    @Override
    public void layout(EditorScreen screen, EditorState state, int x, int y, int width, int height) {
        boolean editable = state.may(PermissionNodes.ABILITIES);
        texts.clear();

        originX = x;
        contentWidth = width;
        paneTop = y;

        clampSelection(state);

        if (picking != Picking.NONE) {
            paneBottom = layoutCatalogue(screen, state, y, editable);
            return;
        }

        plainWordsTop = y + requiredHeight(state, width)
                - (CAPTION_H + Math.max(1, state.abilities().size()) * (NOTE_H + 1));

        int cursor = layoutAbilityBar(screen, state, y, editable);
        Ability ability = current(state);

        if (ability == null) {
            texts.add(new Text(translate("itemsmith.ui.abilities.none_hint"),
                    x + 4, cursor + 3, Theme.TEXT_MUTE, false, 0));
            paneBottom = cursor + ROW_H;
            return;
        }

        cursor = layoutWhenWhere(screen, ability, cursor, editable);
        cursor = layoutActions(screen, ability, cursor, editable);
        cursor = layoutTunings(screen, ability, cursor, editable);

        // The sentence, as a result rather than as an input.
        texts.add(new Text(fit(AbilityPhrase.describe(ability), contentWidth - 8),
                originX + 4, cursor, Theme.GOOD, false, 0));

        paneBottom = cursor + NOTE_H;
    }

    // -- the abilities on the item -------------------------------------------

    private int layoutAbilityBar(EditorScreen screen, EditorState state, int top, boolean editable) {
        int y = header(top, "itemsmith.ui.abilities.list");

        List<Ability> abilities = state.abilities();
        int x = originX + 2;

        for (int index = 0; index < abilities.size(); index++) {
            int position = index;
            boolean active = index == selected;

            SmithButton chip = active
                    ? SmithButton.accent(x, y, 16, CHIP_H,
                            Component.literal(String.valueOf(index + 1)), () -> { })
                    : SmithButton.neutral(x, y, 16, CHIP_H,
                            Component.literal(String.valueOf(index + 1)), () -> {
                                selected = position;
                                screen.refreshLayout();
                            });
            screen.addTabWidget(chip);
            screen.addTip(x, y, 16, CHIP_H, AbilityPhrase.describe(abilities.get(index)));
            x += 19;
        }

        screen.addTabWidget(SmithButton.neutral(x, y, 16, CHIP_H, Component.literal("+"), () -> {
            state.abilities().add(Ability.blank());
            selected = state.abilities().size() - 1;
            screen.refreshLayout();
        }).enabled(editable));
        screen.addTip(x, y, 16, CHIP_H, translate("itemsmith.ui.abilities.add"));

        if (!abilities.isEmpty()) {
            int deleteX = originX + contentWidth - 2 - MINI;
            screen.addTabWidget(SmithButton.danger(deleteX, y, MINI, CHIP_H,
                    Component.literal("x"), () -> {
                        state.abilities().remove(selected);
                        selected = Math.max(0, selected - 1);
                        screen.refreshLayout();
                    }).enabled(editable));
            screen.addTip(deleteX, y, MINI, CHIP_H, translate("itemsmith.ui.abilities.delete"));

            // Fires the ability as it stands, without applying the edit or equipping anything.
            // A composed ability is hard to picture from its own description; watching it once
            // settles in a second what reading the row cannot.
            int testW = 44;
            int testX = deleteX - 3 - testW;
            screen.addTabWidget(SmithButton.neutral(testX, y, testW, CHIP_H,
                    Component.translatable("itemsmith.ui.abilities.test"),
                    () -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                            new com.itemsmith.network.TestAbilityPayload(
                                    state.sessionId(), state.toStack(), selected)))
                    .enabled(editable));
            screen.addTip(testX, y, testW, CHIP_H, translate("itemsmith.ui.abilities.test.tip"));
        }

        return y + ROW_H + GAP;
    }

    /** Trigger and shape share one row: two short answers do not deserve two lines. */
    private int layoutWhenWhere(EditorScreen screen, Ability ability, int y, boolean editable) {
        int half = (contentWidth - 4 - GAP) / 2;
        int labelWidth = 34;

        texts.add(new Text(translate("itemsmith.ui.abilities.when"),
                originX + 2, y + 3, Theme.TEXT_DIM, false, 0));
        int whenX = originX + 2 + labelWidth;
        int whenW = half - labelWidth;
        screen.addTabWidget(SmithButton.neutral(whenX, y, whenW, FIELD_H,
                Component.translatable(ability.trigger().translationKey()), () -> {
                    picking = Picking.TRIGGER;
                    search = "";
                    screen.refreshLayout();
                }).enabled(editable));
        screen.addTip(whenX, y, whenW, FIELD_H,
                translate(ability.trigger().translationKey() + ".desc"));

        int whereLabelX = originX + 2 + half + GAP;
        texts.add(new Text(translate("itemsmith.ui.abilities.where"),
                whereLabelX, y + 3, Theme.TEXT_DIM, false, 0));
        int whereX = whereLabelX + labelWidth;
        int whereW = originX + contentWidth - 2 - whereX;
        screen.addTabWidget(SmithButton.neutral(whereX, y, whereW, FIELD_H,
                Component.translatable(ability.shape().translationKey()), () -> {
                    picking = Picking.SHAPE;
                    search = "";
                    screen.refreshLayout();
                }).enabled(editable));
        screen.addTip(whereX, y, whereW, FIELD_H,
                translate(ability.shape().translationKey() + ".desc"));

        return y + ROW_H + GAP;
    }

    // -- actions -------------------------------------------------------------

    /**
     * One row per action, numbers included.
     *
     * <p>This is the whole point of the layout. Putting the parameters on their own row below
     * the name doubled the height of every ability and bought nothing: a name and two short
     * numbers fit side by side in a full-width row with space to spare.</p>
     */
    private int layoutActions(EditorScreen screen, Ability ability, int top, boolean editable) {
        int y = header(top, "itemsmith.ui.abilities.actions");

        List<ActionStep> steps = ability.actions();
        if (steps.isEmpty()) {
            texts.add(new Text(translate("itemsmith.ui.abilities.no_action"),
                    originX + 4, y + 3, Theme.TEXT_MUTE, false, 0));
            y += ROW_H;
        }

        for (int index = 0; index < steps.size(); index++) {
            ActionStep step = steps.get(index);
            Action action = step.action();
            int position = index;

            texts.add(new Text(String.valueOf(index + 1), originX + 3, y + 3,
                    Theme.TEXT_MUTE, false, 0));

            int params = (action.usesPower() ? 1 : 0) + (action.usesDuration() ? 1 : 0);
            int argument = action.usesArgument() ? 1 : 0;
            int rightSide = params * (PARAM_W + 3) + argument * (PARAM_W * 2 + 3) + MINI + 3;
            int nameWidth = contentWidth - 14 - rightSide;

            screen.addTabWidget(SmithButton.neutral(originX + 12, y, nameWidth, FIELD_H,
                    Component.translatable(action.translationKey()), () -> {
                        picking = Picking.ACTION;
                        pickSlot = position;
                        search = "";
                        screen.refreshLayout();
                    }).enabled(editable));
            screen.addTip(originX + 12, y, nameWidth, FIELD_H, translate(action.descriptionKey()));

            int x = originX + 12 + nameWidth + 3;

            if (action.usesPower()) {
                screen.addTabWidget(param(screen, x, y, PARAM_W, trim(step.power()),
                        action.powerKey(), editable, "\\d{0,5}\\.?\\d{0,2}", text -> {
                            Double parsed = parseDoubleOrNull(text);
                            if (parsed != null) steps.set(position, steps.get(position).withPower(parsed));
                        }));
                screen.addTip(x, y, PARAM_W, FIELD_H, translate(action.powerKey()));
                x += PARAM_W + 3;
            }

            if (action.usesDuration()) {
                screen.addTabWidget(param(screen, x, y, PARAM_W, String.valueOf(step.duration()),
                        action.durationKey(), editable, "\\d{0,5}", text -> {
                            Integer parsed = AppearanceTab.parseIntOrNull(text);
                            if (parsed != null) steps.set(position, steps.get(position).withDuration(parsed));
                        }));
                screen.addTip(x, y, PARAM_W, FIELD_H, translate(action.durationKey()));
                x += PARAM_W + 3;
            }

            if (action.usesArgument()) {
                SmithEditBox box = new SmithEditBox(screen.fontRef(), x, y, PARAM_W * 2, FIELD_H,
                        Component.literal(""));
                box.setMaxLength(48);
                box.setValue(step.argument());
                box.setEditable(editable);
                box.setHint(Component.translatable("itemsmith.ui.abilities.argument")
                        .withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
                box.setResponder(text -> steps.set(position, steps.get(position).withArgument(text)));
                screen.addTabWidget(box);
                screen.addTip(x, y, PARAM_W * 2, FIELD_H,
                        translate("itemsmith.ui.abilities.argument.tip"));
                x += PARAM_W * 2 + 3;
            }

            screen.addTabWidget(SmithButton.danger(originX + contentWidth - 2 - MINI, y, MINI,
                    FIELD_H, Component.literal("x"), () -> {
                        steps.remove(position);
                        screen.refreshLayout();
                    }).enabled(editable));
            y += ROW_H;
        }

        screen.addTabWidget(SmithButton.neutral(originX + 2, y, contentWidth - 4, FIELD_H,
                Component.translatable("itemsmith.ui.abilities.add_action"), () -> {
                    picking = Picking.ACTION;
                    pickSlot = -1;
                    search = "";
                    screen.refreshLayout();
                }).enabled(editable));

        return y + FIELD_H + GAP;
    }

    // -- tunings -------------------------------------------------------------

    /** Only the tunings actually set, as compact label-and-box pairs on a flowing row. */
    private int layoutTunings(EditorScreen screen, Ability ability, int top, boolean editable) {
        int y = header(top, "itemsmith.ui.abilities.tunings");

        var font = Minecraft.getInstance().font;
        int x = originX + 2;
        int rowEnd = originX + contentWidth - 2;
        boolean any = false;

        for (Tuning tuning : Tuning.values()) {
            if (!ability.hasTuning(tuning)) continue;
            any = true;

            String label = translate(tuning.translationKey());
            int cell = font.width(label) + 4 + PARAM_W + MINI + 2;

            if (x + cell > rowEnd) {
                x = originX + 2;
                y += ROW_H;
            }

            texts.add(new Text(label, x, y + 3, Theme.TEXT_DIM, false, 0));
            int boxX = x + font.width(label) + 4;

            screen.addTabWidget(param(screen, boxX, y, PARAM_W, trim(ability.tuning(tuning)),
                    tuning.translationKey(), editable, "\\d{0,5}\\.?\\d{0,2}", text -> {
                        Double parsed = parseDoubleOrNull(text);
                        if (parsed != null) ability.tuning(tuning, parsed);
                    }));
            screen.addTip(x, y, cell, FIELD_H, translate(tuning.translationKey() + ".desc"));

            screen.addTabWidget(SmithButton.danger(boxX + PARAM_W + 2, y, MINI, FIELD_H,
                    Component.literal("x"), () -> {
                        ability.clearTuning(tuning);
                        screen.refreshLayout();
                    }).enabled(editable));

            x += cell + GAP;
        }

        if (!any) {
            String note = translate("itemsmith.ui.abilities.no_tuning");
            texts.add(new Text(note, x, y + 3, Theme.TEXT_MUTE, false, 0));
            x += font.width(note) + GAP;
        }

        if (x + MINI > rowEnd) {
            x = originX + 2;
            y += ROW_H;
        }
        screen.addTabWidget(SmithButton.neutral(x, y, MINI, FIELD_H, Component.literal("+"), () -> {
            picking = Picking.TUNING;
            search = "";
            screen.refreshLayout();
        }).enabled(editable));
        screen.addTip(x, y, MINI, FIELD_H, translate("itemsmith.ui.abilities.add_tuning"));

        return y + ROW_H + GAP;
    }

    private int tuningRows(Ability ability, int width) {
        var font = Minecraft.getInstance().font;
        int x = 2;
        int rows = 1;

        for (Tuning tuning : Tuning.values()) {
            if (!ability.hasTuning(tuning)) continue;

            int cell = font.width(translate(tuning.translationKey())) + 4 + PARAM_W + MINI + 2;
            if (x + cell > width - 2) {
                x = 2;
                rows++;
            }
            x += cell + GAP;
        }
        if (x + MINI > width - 2) rows++;
        return rows;
    }

    // -- the catalogue -------------------------------------------------------

    /**
     * The only modal moment: choosing what a slot should be.
     *
     * <p>It carries a search box because anyone building their fiftieth item knows the name
     * and wants to type three letters, not scroll a wall of twenty options.</p>
     */
    private int layoutCatalogue(EditorScreen screen, EditorState state, int top, boolean editable) {
        Ability ability = current(state);
        if (ability == null) {
            picking = Picking.NONE;
            return top;
        }

        int y = header(top, switch (picking) {
            case TRIGGER -> "itemsmith.ui.abilities.pick_trigger";
            case SHAPE -> "itemsmith.ui.abilities.pick_shape";
            case ACTION -> "itemsmith.ui.abilities.pick_action";
            default -> "itemsmith.ui.abilities.pick_tuning";
        });

        SmithEditBox box = new SmithEditBox(screen.fontRef(), originX + 2, y,
                contentWidth - 4 - MINI - 3, FIELD_H, Component.literal(""));
        box.setMaxLength(24);
        box.setValue(search);
        box.setHint(Component.translatable("itemsmith.ui.abilities.search")
                .withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
        box.setResponder(text -> {
            search = text;
            screen.refreshLayout();
        });
        screen.addTabWidget(box);

        screen.addTabWidget(SmithButton.neutral(originX + contentWidth - 2 - MINI, y, MINI,
                FIELD_H, Component.literal("x"), () -> close(screen)));
        screen.addTip(originX + contentWidth - 2 - MINI, y, MINI, FIELD_H,
                translate("itemsmith.ui.abilities.cancel"));
        y += FIELD_H + GAP;

        List<Entry> entries = entries(ability);
        int columns = contentWidth >= 260 ? 2 : 1;
        int columnWidth = (contentWidth - 4 - (columns - 1) * GAP) / columns;
        int rows = Math.max(1, (entries.size() + columns - 1) / columns);

        for (int index = 0; index < entries.size(); index++) {
            Entry entry = entries.get(index);
            int column = index / rows;
            int row = index % rows;

            int cellX = originX + 2 + column * (columnWidth + GAP);
            int cellY = y + row * (CHIP_H + NOTE_H + 2);

            SmithButton button = entry.current()
                    ? SmithButton.accent(cellX, cellY, columnWidth, CHIP_H,
                            Component.translatable(entry.nameKey()), () -> {
                                entry.pick().run();
                                close(screen);
                            })
                    : SmithButton.neutral(cellX, cellY, columnWidth, CHIP_H,
                            Component.translatable(entry.nameKey()), () -> {
                                if (editable) entry.pick().run();
                                close(screen);
                            });
            screen.addTabWidget(button);

            texts.add(new Text(fit(translate(entry.descKey()), columnWidth - 4),
                    cellX + 2, cellY + CHIP_H + 1, Theme.TEXT_MUTE, false, 0));
        }

        if (entries.isEmpty()) {
            texts.add(new Text(translate("itemsmith.ui.stats.no_match"),
                    originX + 4, y + 3, Theme.TEXT_MUTE, false, 0));
        }

        return y + rows * (CHIP_H + NOTE_H + 2) + FIELD_H + GAP;
    }

    private record Entry(String nameKey, String descKey, boolean current, Runnable pick) {}

    /** The catalogue for whatever is being picked, filtered by the search box. */
    private List<Entry> entries(Ability ability) {
        List<Entry> entries = new ArrayList<>();

        switch (picking) {
            case TRIGGER -> {
                for (Trigger trigger : Trigger.values()) {
                    entries.add(new Entry(trigger.translationKey(),
                            trigger.translationKey() + ".desc",
                            ability.trigger() == trigger, () -> ability.trigger(trigger)));
                }
            }
            case SHAPE -> {
                for (Shape shape : Shape.values()) {
                    entries.add(new Entry(shape.translationKey(), shape.translationKey() + ".desc",
                            ability.shape() == shape, () -> ability.shape(shape)));
                }
            }
            case ACTION -> {
                for (Action action : Action.values()) {
                    entries.add(new Entry(action.translationKey(), action.descriptionKey(), false,
                            () -> {
                                if (pickSlot >= 0 && pickSlot < ability.actions().size()) {
                                    ability.actions().set(pickSlot, ActionStep.defaultFor(action));
                                } else {
                                    ability.actions().add(ActionStep.defaultFor(action));
                                }
                            }));
                }
            }
            case TUNING -> {
                for (Tuning tuning : Tuning.values()) {
                    if (ability.hasTuning(tuning)) continue;
                    entries.add(new Entry(tuning.translationKey(),
                            tuning.translationKey() + ".desc", false,
                            () -> ability.tuning(tuning, tuning.defaultValue())));
                }
            }
            default -> { }
        }

        if (search.isBlank()) return entries;

        // Matching the description too, so "explode" finds an action whose French name the
        // staff member does not happen to know.
        String needle = search.toLowerCase(Locale.ROOT).trim();
        List<Entry> matches = new ArrayList<>();
        for (Entry entry : entries) {
            String haystack = (translate(entry.nameKey()) + " " + translate(entry.descKey()))
                    .toLowerCase(Locale.ROOT);
            if (haystack.contains(needle)) matches.add(entry);
        }
        return matches;
    }

    private void close(EditorScreen screen) {
        picking = Picking.NONE;
        pickSlot = -1;
        search = "";
        screen.refreshLayout();
    }

    // -- drawing -------------------------------------------------------------

    @Override
    public void renderContent(GuiGraphics g, Font font, EditorState state, int mouseX, int mouseY) {
        // With no ability the form already says so, in the same place.
        if (picking == Picking.NONE && current(state) != null) renderPlainWords(g, font, state);
        Theme.card(g, originX - 2, paneTop - 5, contentWidth + 4, paneBottom - paneTop + 9);

        for (Text text : texts) {
            if (text.rule()) {
                Theme.section(g, font, text.value(), text.x(), text.y(), text.width());
            } else {
                g.drawString(font, text.value(), text.x(), text.y(), text.color(), true);
            }
        }
    }

    // -- helpers -------------------------------------------------------------

    private int header(int y, String titleKey) {
        texts.add(new Text(translate(titleKey), originX + 2, y, Theme.ACCENT_HI, true,
                contentWidth - 4));
        return y + CAPTION_H;
    }

    /** A short numeric box whose placeholder names the unit, so no label is needed. */
    private SmithEditBox param(EditorScreen screen, int x, int y, int width, String value,
                               String hintKey, boolean editable, String filter,
                               java.util.function.Consumer<String> onChange) {
        SmithEditBox box = new SmithEditBox(screen.fontRef(), x, y, width, FIELD_H,
                Component.literal(""));
        box.setMaxLength(8);
        box.setValue(value);
        box.setEditable(editable);
        box.setFilter(text -> text.matches(filter));
        box.setHint(Component.translatable(hintKey).withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
        box.setResponder(onChange);
        return box;
    }

    private Ability current(EditorState state) {
        List<Ability> abilities = state.abilities();
        return selected >= 0 && selected < abilities.size() ? abilities.get(selected) : null;
    }

    private void clampSelection(EditorState state) {
        if (selected >= state.abilities().size()) {
            selected = Math.max(0, state.abilities().size() - 1);
        }
        if (current(state) == null) picking = Picking.NONE;
    }

    private static String fit(String text, int width) {
        var font = Minecraft.getInstance().font;
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - 6) + "...";
    }

    private static String trim(double value) {
        return value == Math.floor(value) && !Double.isInfinite(value)
                ? String.valueOf((long) value)
                : String.valueOf(value);
    }

    private static Double parseDoubleOrNull(String value) {
        if (value == null || value.isBlank() || ".".equals(value)) return null;
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * What the abilities on this item will read as, a sentence each.
     *
     * <p>A composed ability is a trigger, a shape, a list of actions and their tunings, which
     * is legible as a form and not as a sentence. This is the sentence, and it is the quickest
     * way to notice that a rule fires on the wrong thing. It used to live in a preview tab of
     * its own, a screen away from the form it describes.</p>
     */
    private void renderPlainWords(GuiGraphics g, Font font, EditorState state) {
        int y = plainWordsTop;
        Theme.section(g, font, translate("itemsmith.preview.abilities"), originX, y, contentWidth);
        y += CAPTION_H;

        if (state.abilities().isEmpty()) {
            g.drawString(font, translate("itemsmith.preview.no_abilities"), originX, y,
                    Theme.TEXT_MUTE, true);
            return;
        }

        for (Ability ability : state.abilities()) {
            String phrase = com.itemsmith.ability.AbilityPhrase.describe(ability);
            g.drawString(font, shorten(font, phrase, contentWidth), originX, y,
                    Theme.TEXT_DIM, true);
            y += NOTE_H + 1;
        }
    }

    private static String shorten(Font font, String text, int width) {
        return font.width(text) <= width
                ? text : font.plainSubstrByWidth(text, Math.max(8, width - 6)) + "...";
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
