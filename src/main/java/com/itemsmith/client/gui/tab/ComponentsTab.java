package com.itemsmith.client.gui.tab;

import com.itemsmith.client.gui.Columns;
import com.itemsmith.client.gui.EditorScreen;
import com.itemsmith.client.gui.EditorTab;
import com.itemsmith.client.gui.Metrics;
import com.itemsmith.client.gui.Theme;
import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.gui.widget.SmithEditBox;
import com.itemsmith.client.gui.widget.SmithToggle;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.permission.PermissionNodes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.alchemy.Potion;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Components: food and potion on the left, tooltip and material flags on the right.
 *
 * <p>Covers the components a staff member reaches for. The genuinely structural ones --
 * armour trims, tool rules, block predicates -- are left to the raw NBT tab rather than
 * given a half-built form here: a form that can only express half of a component is worse
 * than no form, because it silently drops the other half on save.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ComponentsTab implements EditorTab {

    private static final int FIELD_H = Metrics.FIELD;
    private static final int ROW_H = Metrics.ROW;
    private static final int CAPTION_H = Metrics.CAPTION;
    private static final int GAP = Metrics.GAP;
    private static final int MAX_SUGGESTIONS = 5;

    private String potionFilter = "";

    private int leftX;
    private int rightX;
    private int paneTop;
    private int leftBottom;
    private int rightBottom;
    private int leftWidth;
    private int rightWidth;
    private int labelWidth;
    private boolean centered;

    private int foodCaptionY;
    private int potionCaptionY;
    private int flagsCaptionY;
    private final int[] foodRowY = new int[3];
    private final int[] flagRowY = new int[6];
    private int rulesCaptionY;
    private final int[] ruleRowY = new int[3];
    private int currentPotionY;
    private int noMatchY = -1;

    @Override
    public Center center() {
        return Center.ITEM;
    }

    @Override
    public String labelKey() {
        return "itemsmith.ui.tab.components";
    }

    @Override
    public String requiredNode() {
        return PermissionNodes.COMPONENTS;
    }

    @Override
    public int requiredHeight(EditorState state, int width) {
        int left = CAPTION_H + ROW_H * 3 + GAP
                + CAPTION_H + ROW_H + FIELD_H + 4 + MAX_SUGGESTIONS * ROW_H;
        int right = CAPTION_H + ROW_H * 6 + GAP + CAPTION_H + ROW_H * 3;
        return Math.max(left, right);
    }

    @Override
    public void layout(EditorScreen screen, EditorState state, int x, int y, int width, int height) {
        boolean editable = state.may(PermissionNodes.COMPONENTS);

        Columns columns = Columns.of(x, width, 55);
        leftWidth = columns.leftWidth();
        rightWidth = columns.rightWidth();
        leftX = columns.leftX();
        rightX = columns.rightX();
        // Between the item and the edge the labels need the room, and a switch very little.
        labelWidth = Columns.wide(width) ? leftWidth - 30 : Metrics.labelColumn(leftWidth);

        paneTop = y;
        layoutFoodAndPotion(screen, state, y, editable);
        centered = Columns.wide(width);
        layoutFlags(screen, state, y, editable);
    }

    // -- left pane -----------------------------------------------------------

    private void layoutFoodAndPotion(EditorScreen screen, EditorState state, int top, boolean editable) {
        int y = top;
        foodCaptionY = y;
        y += CAPTION_H;

        int valueX = leftX + labelWidth + 4;
        int valueW = leftWidth - labelWidth - 6;

        foodRowY[0] = y;
        SmithEditBox nutrition = new SmithEditBox(screen.fontRef(), valueX, y, valueW, FIELD_H,
                Component.literal(""));
        nutrition.setMaxLength(4);
        nutrition.setValue(state.foodNutrition() == null ? "" : String.valueOf(state.foodNutrition()));
        nutrition.setEditable(editable);
        nutrition.setFilter(text -> text.matches("\\d{0,3}"));
        nutrition.setResponder(text -> state.foodNutrition(AppearanceTab.parseIntOrNull(text)));
        screen.addTabWidget(nutrition);
        y += ROW_H;

        foodRowY[1] = y;
        SmithEditBox saturation = new SmithEditBox(screen.fontRef(), valueX, y, valueW, FIELD_H,
                Component.literal(""));
        saturation.setMaxLength(6);
        saturation.setValue(state.foodSaturation() == null ? "" : trim(state.foodSaturation()));
        saturation.setEditable(editable);
        saturation.setFilter(text -> text.matches("\\d{0,3}\\.?\\d{0,2}"));
        saturation.setResponder(text -> state.foodSaturation(parseFloatOrNull(text)));
        screen.addTabWidget(saturation);
        y += ROW_H;

        foodRowY[2] = y;
        boolean alwaysEat = state.foodAlwaysEat();
        screen.addTabWidget(toggle(valueX, y, valueW, alwaysEat, editable, () -> {
            state.foodAlwaysEat(!alwaysEat);
            screen.refreshLayout();
        }));
        y += ROW_H + GAP;

        potionCaptionY = y;
        y += CAPTION_H;

        currentPotionY = y;
        Holder<Potion> current = state.potion();
        if (current != null) {
            screen.addTabWidget(SmithButton.danger(leftX + 2, y, leftWidth - 4, FIELD_H,
                    Component.translatable("itemsmith.ui.components.clear_potion"), () -> {
                        state.potion(null);
                        screen.refreshLayout();
                    }).enabled(editable));
        }
        y += ROW_H;

        SmithEditBox search = new SmithEditBox(screen.fontRef(), leftX + 2, y,
                leftWidth - 4, FIELD_H, Component.literal(""));
        search.setMaxLength(32);
        search.setValue(potionFilter);
        search.setEditable(editable);
        search.setHint(Component.translatable("itemsmith.ui.components.search_potion")
                .withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
        search.setResponder(value -> {
            potionFilter = value;
            screen.refreshLayout();
        });
        screen.addTabWidget(search);
        y += FIELD_H + 4;

        List<Holder.Reference<Potion>> matches = potionSuggestions();
        noMatchY = matches.isEmpty() ? y : -1;

        for (Holder.Reference<Potion> holder : matches) {
            screen.addTabWidget(SmithButton.neutral(leftX + 2, y, leftWidth - 4, FIELD_H,
                    Component.literal(potionName(holder)), () -> {
                        state.potion(holder);
                        potionFilter = "";
                        screen.refreshLayout();
                    }).enabled(editable));
            y += ROW_H;
        }

        leftBottom = y;
    }

    // -- right pane ----------------------------------------------------------

    private void layoutFlags(EditorScreen screen, EditorState state, int top, boolean editable) {
        int y = top;
        flagsCaptionY = y;
        y += CAPTION_H;

        int valueX = centered ? rightX + rightWidth - 30
                : rightX + Math.min(84, rightWidth / 2) + 4;
        int valueW = rightX + rightWidth - valueX - 2;

        flagRowY[0] = y;
        boolean fireResistant = state.fireResistant();
        screen.addTabWidget(toggle(valueX, y, valueW, fireResistant, editable, () -> {
            state.fireResistant(!fireResistant);
            screen.refreshLayout();
        }));
        y += ROW_H;

        flagRowY[1] = y;
        boolean hideAttributes = state.hideAttributes();
        screen.addTabWidget(toggle(valueX, y, valueW, hideAttributes,
                state.may(PermissionNodes.STATS), () -> {
            state.hideAttributes(!hideAttributes);
            screen.refreshLayout();
        }));
        y += ROW_H;

        flagRowY[2] = y;
        boolean hideEnchantments = state.hideEnchantments();
        screen.addTabWidget(toggle(valueX, y, valueW, hideEnchantments,
                state.may(PermissionNodes.STATS), () -> {
            state.hideEnchantments(!hideEnchantments);
            screen.refreshLayout();
        }));
        y += ROW_H;

        flagRowY[3] = y;
        boolean hideUnbreakable = state.hideUnbreakable();
        screen.addTabWidget(toggle(valueX, y, valueW, hideUnbreakable,
                state.may(PermissionNodes.STATS), () -> {
            state.hideUnbreakable(!hideUnbreakable);
            screen.refreshLayout();
        }));
        y += ROW_H;

        flagRowY[4] = y;
        boolean hideAdditional = state.hideAdditionalTooltip();
        screen.addTabWidget(toggle(valueX, y, valueW, hideAdditional,
                state.may(PermissionNodes.APPEARANCE), () -> {
            state.hideAdditionalTooltip(!hideAdditional);
            screen.refreshLayout();
        }));
        y += ROW_H;

        flagRowY[5] = y;
        boolean hideAll = state.hideTooltip();
        screen.addTabWidget(toggle(valueX, y, valueW, hideAll,
                state.may(PermissionNodes.APPEARANCE), () -> {
            state.hideTooltip(!hideAll);
            screen.refreshLayout();
        }));
        y += ROW_H + GAP;

        // The standing rules live here rather than with the abilities: they have no trigger
        // and no shape, they are simply true of the item, exactly like the flags above.
        rulesCaptionY = y;
        y += CAPTION_H;

        ruleRowY[0] = y;
        boolean soulbound = state.soulbound();
        screen.addTabWidget(toggle(valueX, y, valueW, soulbound,
                state.may(PermissionNodes.ABILITIES), () -> {
            state.soulbound(!soulbound);
            screen.refreshLayout();
        }));
        y += ROW_H;

        ruleRowY[1] = y;
        boolean ownerLock = state.ownerLock();
        screen.addTabWidget(toggle(valueX, y, valueW, ownerLock,
                state.may(PermissionNodes.ABILITIES), () -> {
            state.ownerLock(!ownerLock);
            screen.refreshLayout();
        }));
        y += ROW_H;

        ruleRowY[2] = y;
        SmithEditBox expire = new SmithEditBox(screen.fontRef(), valueX, y, valueW, FIELD_H,
                Component.literal(""));
        expire.setMaxLength(5);
        expire.setValue(state.expireHours() == 0 ? "" : String.valueOf(state.expireHours()));
        expire.setEditable(state.may(PermissionNodes.ABILITIES));
        expire.setFilter(text -> text.matches("\\d{0,5}"));
        expire.setResponder(text -> {
            Integer parsed = AppearanceTab.parseIntOrNull(text);
            state.expireHours(parsed == null ? 0 : parsed);
        });
        screen.addTabWidget(expire);
        screen.addTip(valueX, y, valueW, FIELD_H, translate("itemsmith.ui.rule.expire.tip"));

        rightBottom = y + FIELD_H;
    }

    // -- captions ------------------------------------------------------------

    @Override
    public void renderContent(GuiGraphics g, Font font, EditorState state, int mouseX, int mouseY) {
        // Two cards, drawn before anything else so every control sits on a surface rather
        // than floating on the window background. This is what separates a form from a list
        // of loose widgets.
        Theme.card(g, leftX - 2, paneTop - 5, leftWidth + 2, leftBottom - paneTop + 9);
        Theme.card(g, rightX - 2, paneTop - 5, rightWidth + 2, rightBottom - paneTop + 9);

        Theme.section(g, font, translate("itemsmith.ui.section.food"),
                leftX + 2, foodCaptionY, leftWidth - 4);

        String[] foodLabels = {
                "itemsmith.ui.field.nutrition",
                "itemsmith.ui.field.saturation",
                "itemsmith.ui.field.always_eat"};
        for (int i = 0; i < foodLabels.length; i++) {
            g.drawString(font, translate(foodLabels[i]), leftX + 2, foodRowY[i] + 3,
                    Theme.TEXT_DIM, true);
        }

        Theme.section(g, font, translate("itemsmith.ui.section.potion"),
                leftX + 2, potionCaptionY, leftWidth - 4);
        if (state.potion() == null) {
            g.drawString(font, translate("itemsmith.ui.components.no_potion"),
                    leftX + 4, currentPotionY + 3, Theme.TEXT_MUTE, true);
        }
        if (noMatchY >= 0) {
            g.drawString(font, translate("itemsmith.ui.stats.no_match"),
                    leftX + 4, noMatchY + 3, Theme.TEXT_MUTE, true);
        }

        Theme.section(g, font, translate("itemsmith.ui.section.flags"),
                rightX + 2, flagsCaptionY, rightWidth - 4);

        String[] flagLabels = {
                "itemsmith.ui.field.fire_resistant",
                "itemsmith.ui.field.hide_attributes",
                "itemsmith.ui.field.hide_enchantments",
                "itemsmith.ui.field.hide_unbreakable",
                "itemsmith.ui.field.hide_extra",
                "itemsmith.ui.field.hide_tooltip"};
        for (int i = 0; i < flagLabels.length; i++) {
            g.drawString(font, translate(flagLabels[i]), rightX + 2, flagRowY[i] + 3,
                    Theme.TEXT_DIM, true);
        }

        Theme.section(g, font, translate("itemsmith.ui.section.rules"),
                rightX + 2, rulesCaptionY, rightWidth - 4);

        String[] ruleLabels = {
                "itemsmith.ui.rule.soulbound",
                "itemsmith.ui.rule.owner_lock",
                "itemsmith.ui.rule.expire"};
        for (int i = 0; i < ruleLabels.length; i++) {
            g.drawString(font, translate(ruleLabels[i]), rightX + 2, ruleRowY[i] + 3,
                    Theme.TEXT_DIM, true);
        }
    }

    // -- helpers -------------------------------------------------------------

    private SmithToggle toggle(int x, int y, int width, boolean on, boolean editable, Runnable action) {
        SmithToggle widget = new SmithToggle(x, y, width, FIELD_H, () -> on, value -> action.run());
        widget.active = editable;
        return widget;
    }

    private List<Holder.Reference<Potion>> potionSuggestions() {
        List<Holder.Reference<Potion>> matches = new ArrayList<>();

        var level = Minecraft.getInstance().level;
        if (level == null) return matches;

        Registry<Potion> registry = level.registryAccess().registryOrThrow(Registries.POTION);
        String needle = potionFilter.toLowerCase(Locale.ROOT).trim();

        for (Holder.Reference<Potion> holder : registry.holders().toList()) {
            if (matches.size() >= MAX_SUGGESTIONS) break;
            String id = holder.key().location().getPath();
            if (!needle.isEmpty() && !id.contains(needle)) continue;
            matches.add(holder);
        }
        return matches;
    }

    private static String potionName(Holder.Reference<Potion> holder) {
        String id = holder.key().location().getPath().replace('_', ' ');
        return id.substring(0, 1).toUpperCase(Locale.ROOT) + id.substring(1);
    }

    private static String trim(float value) {
        return value == Math.floor(value) ? String.valueOf((int) value) : String.valueOf(value);
    }

    private static Float parseFloatOrNull(String value) {
        if (value == null || value.isBlank() || ".".equals(value)) return null;
        try {
            return Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
