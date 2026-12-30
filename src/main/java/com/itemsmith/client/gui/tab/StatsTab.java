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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Stats: durability and attribute modifiers on the left, enchantments on the right.
 *
 * <p>Enchantments are picked from a filtered list rather than cycled. There are dozens of
 * them once datapacks are counted, and cycling through dozens to reach Mending is not an
 * interface, it is a punishment. Attributes are cycled because there are only a handful and
 * they change far less often.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class StatsTab implements EditorTab {

    private static final int FIELD_H = Metrics.FIELD;
    private static final int ROW_H = Metrics.ROW;
    private static final int MINI = Metrics.MINI;
    private static final int CAPTION_H = Metrics.CAPTION;
    private static final int GAP = Metrics.GAP;
    private static final int MAX_SUGGESTIONS = 6;

    private String enchantFilter = "";

    /** Text drawn by renderContent, collected while laying widgets out. */
    private record Caption(String text, int x, int y, int color) {}

    private final List<Caption> captions = new ArrayList<>();

    private int leftX;
    private int rightX;
    private int paneTop;
    private int leftBottom;
    private int rightBottom;
    private int leftWidth;
    private int rightWidth;
    private int labelWidth;

    private int durabilityCaptionY;
    private int attributesCaptionY;
    private int enchantCaptionY;
    private int addEnchantCaptionY;
    private final int[] durabilityRowY = new int[5];
    private int emptyAttributesY = -1;
    private int emptyEnchantsY = -1;
    private int noMatchY = -1;

    @Override
    public Center center() {
        return Center.ITEM;
    }

    @Override
    public String labelKey() {
        return "itemsmith.ui.tab.stats";
    }

    @Override
    public String requiredNode() {
        return PermissionNodes.STATS;
    }

    @Override
    public int requiredHeight(EditorState state, int width) {
        int attributeRows = Math.max(1, state.attributes().size()) * ROW_H * 2;
        int left = CAPTION_H + ROW_H * 5 + GAP
                + CAPTION_H + attributeRows + FIELD_H;

        int enchantRows = Math.max(1, state.enchantments().size()) * ROW_H;
        int right = CAPTION_H + enchantRows + GAP
                + CAPTION_H + FIELD_H + 4 + MAX_SUGGESTIONS * ROW_H;

        return Math.max(left, right);
    }

    @Override
    public void layout(EditorScreen screen, EditorState state, int x, int y, int width, int height) {
        boolean editable = state.may(PermissionNodes.STATS);
        captions.clear();

        Columns columns = Columns.of(x, width, 52);
        leftWidth = columns.leftWidth();
        rightWidth = columns.rightWidth();
        leftX = columns.leftX();
        rightX = columns.rightX();
        labelWidth = Columns.wide(width) ? Math.min(104, leftWidth - 40)
                : Metrics.labelColumn(leftWidth);

        paneTop = y;
        layoutDurability(screen, state, y, editable);
        layoutEnchantments(screen, state, y, editable);
    }

    // -- left pane -----------------------------------------------------------

    private void layoutDurability(EditorScreen screen, EditorState state, int top, boolean editable) {
        int y = top;
        durabilityCaptionY = y;
        y += CAPTION_H;

        int valueX = leftX + labelWidth + 4;
        int valueW = leftWidth - labelWidth - 6;

        durabilityRowY[0] = y;
        screen.addTabWidget(numberField(screen, valueX, y, valueW, state.maxDamage(), editable,
                state::maxDamage));
        y += ROW_H;

        durabilityRowY[1] = y;
        screen.addTabWidget(numberField(screen, valueX, y, valueW, state.damage(), editable,
                state::damage));
        y += ROW_H;

        durabilityRowY[2] = y;
        screen.addTabWidget(new SmithToggle(valueX, y, valueW, FIELD_H,
                state::unbreakable,
                on -> {
                    state.unbreakable(on);
                    screen.refreshLayout();
                }).enabled(editable));
        screen.addTip(valueX, y, valueW, FIELD_H, translate("itemsmith.ui.field.unbreakable.tip"));
        y += ROW_H;

        durabilityRowY[3] = y;
        screen.addTabWidget(numberField(screen, valueX, y, valueW, state.repairCost(), editable,
                state::repairCost));
        y += ROW_H;

        durabilityRowY[4] = y;
        screen.addTabWidget(numberField(screen, valueX, y, valueW, state.maxStackSize(), editable,
                state::maxStackSize));
        y += ROW_H + GAP;

        attributesCaptionY = y;
        y += CAPTION_H;

        List<EditorState.AttributeEntry> entries = state.attributes();
        emptyAttributesY = entries.isEmpty() ? y : -1;

        for (int index = 0; index < entries.size(); index++) {
            EditorState.AttributeEntry entry = entries.get(index);
            int position = index;

            // Two rows per modifier: naming it, then its numbers. One row would leave each
            // control too narrow to read at any GUI scale.
            screen.addTabWidget(SmithButton.neutral(leftX + 2, y, leftWidth - 4 - MINI - 2, FIELD_H,
                    Component.translatable(entry.attribute.value().getDescriptionId()), () -> {
                        entry.attribute = cycleAttribute(entry.attribute);
                        screen.refreshLayout();
                    }).enabled(editable));
            screen.addTabWidget(SmithButton.danger(leftX + leftWidth - 2 - MINI, y, MINI, FIELD_H,
                    Component.literal("x"), () -> {
                        state.attributes().remove(position);
                        screen.refreshLayout();
                    }).enabled(editable));
            y += ROW_H;

            int third = (leftWidth - 4 - 4) / 3;
            SmithEditBox amountBox = new SmithEditBox(screen.fontRef(), leftX + 2, y, third,
                    FIELD_H, Component.literal(""));
            amountBox.setMaxLength(12);
            amountBox.setValue(trimNumber(entry.amount));
            amountBox.setEditable(editable);
            amountBox.setFilter(value -> value.matches("-?\\d*\\.?\\d*"));
            amountBox.setResponder(value -> {
                Double parsed = parseDoubleOrNull(value);
                if (parsed != null) entry.amount = parsed;
            });
            screen.addTabWidget(amountBox);

            screen.addTabWidget(SmithButton.neutral(leftX + 4 + third, y, third, FIELD_H,
                    Component.literal(operationLabel(entry.operation)), () -> {
                        entry.operation = cycleOperation(entry.operation);
                        screen.refreshLayout();
                    }).enabled(editable));

            screen.addTabWidget(SmithButton.neutral(leftX + 6 + third * 2, y, third, FIELD_H,
                    Component.literal(slotLabel(entry.slot)), () -> {
                        entry.slot = cycleSlot(entry.slot);
                        screen.refreshLayout();
                    }).enabled(editable));
            y += ROW_H;
        }

        if (entries.isEmpty()) y += ROW_H;

        screen.addTabWidget(SmithButton.neutral(leftX + 2, y, leftWidth - 4, FIELD_H,
                Component.translatable("itemsmith.ui.stats.add_attribute"), () -> {
                    state.attributes().add(new EditorState.AttributeEntry(
                            defaultAttribute(), 1.0D,
                            AttributeModifier.Operation.ADD_VALUE,
                            EquipmentSlotGroup.MAINHAND));
                    screen.refreshLayout();
                }).enabled(editable));

        leftBottom = y + FIELD_H;
    }

    // -- right pane ----------------------------------------------------------

    private void layoutEnchantments(EditorScreen screen, EditorState state, int top, boolean editable) {
        int y = top;
        enchantCaptionY = y;
        y += CAPTION_H;

        List<EditorState.EnchantEntry> applied = state.enchantments();
        emptyEnchantsY = applied.isEmpty() ? y : -1;

        for (int index = 0; index < applied.size(); index++) {
            EditorState.EnchantEntry entry = applied.get(index);
            int position = index;

            // The name and the level are drawn as text, not as disabled buttons. A greyed-out
            // button reads as "broken control", which is the opposite of what a label says.
            int controls = MINI * 3 + 4 + 22;
            int nameWidth = rightWidth - 4 - controls;
            String name = entry.enchantment.value().description().getString();
            captions.add(new Caption(fit(name, nameWidth), rightX + 4, y + 3, Theme.TEXT));

            int cursor = rightX + 2 + nameWidth + 2;
            screen.addTabWidget(SmithButton.neutral(cursor, y, MINI, FIELD_H,
                    Component.literal("-"), () -> {
                        entry.level = Math.max(1, entry.level - 1);
                        screen.refreshLayout();
                    }).enabled(editable));
            cursor += MINI + 1;

            captions.add(new Caption(String.valueOf(entry.level), cursor + 6, y + 3,
                    Theme.ACCENT_HI));
            cursor += 21;

            screen.addTabWidget(SmithButton.neutral(cursor, y, MINI, FIELD_H,
                    Component.literal("+"), () -> {
                        entry.level++;
                        screen.refreshLayout();
                    }).enabled(editable));
            cursor += MINI + 1;

            screen.addTabWidget(SmithButton.danger(cursor, y, MINI, FIELD_H,
                    Component.literal("x"), () -> {
                        state.enchantments().remove(position);
                        screen.refreshLayout();
                    }).enabled(editable));
            y += ROW_H;
        }

        if (applied.isEmpty()) y += ROW_H;
        y += GAP;

        addEnchantCaptionY = y;
        y += CAPTION_H;

        SmithEditBox search = new SmithEditBox(screen.fontRef(), rightX + 2, y,
                rightWidth - 4, FIELD_H, Component.literal(""));
        search.setMaxLength(32);
        search.setValue(enchantFilter);
        search.setEditable(editable);
        search.setHint(Component.translatable("itemsmith.ui.stats.search")
                .withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
        search.setResponder(value -> {
            enchantFilter = value;
            screen.refreshLayout();
        });
        screen.addTabWidget(search);
        y += FIELD_H + 4;

        List<Holder.Reference<Enchantment>> matches = suggestions(state);
        noMatchY = matches.isEmpty() ? y : -1;

        for (Holder.Reference<Enchantment> holder : matches) {
            screen.addTabWidget(SmithButton.neutral(rightX + 2, y, rightWidth - 4, FIELD_H,
                    holder.value().description(), () -> {
                        state.enchantments().add(new EditorState.EnchantEntry(holder, 1));
                        enchantFilter = "";
                        screen.refreshLayout();
                    }).enabled(editable));
            y += ROW_H;
        }

        rightBottom = y;
    }

    /** Enchantments matching the filter, minus those already on the item. */
    private List<Holder.Reference<Enchantment>> suggestions(EditorState state) {
        List<Holder.Reference<Enchantment>> matches = new ArrayList<>();

        Registry<Enchantment> registry = enchantmentRegistry();
        if (registry == null) return matches;

        String needle = enchantFilter.toLowerCase(Locale.ROOT).trim();
        for (Holder.Reference<Enchantment> holder : registry.holders().toList()) {
            if (matches.size() >= MAX_SUGGESTIONS) break;
            if (isApplied(state, holder)) continue;

            String name = holder.value().description().getString().toLowerCase(Locale.ROOT);
            String id = holder.key().location().getPath();
            if (!needle.isEmpty() && !name.contains(needle) && !id.contains(needle)) continue;

            matches.add(holder);
        }
        return matches;
    }

    private static boolean isApplied(EditorState state, Holder<Enchantment> holder) {
        for (EditorState.EnchantEntry entry : state.enchantments()) {
            if (entry.enchantment.value() == holder.value()) return true;
        }
        return false;
    }

    /**
     * Enchantments live in a datapack registry, so they are reached through the level rather
     * than {@code BuiltInRegistries}. Null before a world is loaded, which cannot happen
     * while this screen is open but is cheap to guard.
     */
    private static Registry<Enchantment> enchantmentRegistry() {
        var level = Minecraft.getInstance().level;
        return level == null ? null : level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
    }

    // -- captions ------------------------------------------------------------

    @Override
    public void renderContent(GuiGraphics g, Font font, EditorState state, int mouseX, int mouseY) {
        // Two cards, drawn before anything else so every control sits on a surface rather
        // than floating on the window background. This is what separates a form from a list
        // of loose widgets.
        Theme.card(g, leftX - 2, paneTop - 5, leftWidth + 2, leftBottom - paneTop + 9);
        Theme.card(g, rightX - 2, paneTop - 5, rightWidth + 2, rightBottom - paneTop + 9);

        Theme.section(g, font, translate("itemsmith.ui.section.durability"),
                leftX + 2, durabilityCaptionY, leftWidth - 4);

        String[] labels = {
                "itemsmith.ui.field.max_damage",
                "itemsmith.ui.field.damage",
                "itemsmith.ui.field.unbreakable",
                "itemsmith.ui.field.repair_cost",
                "itemsmith.ui.field.stack_size"};
        for (int i = 0; i < labels.length; i++) {
            g.drawString(font, translate(labels[i]), leftX + 2, durabilityRowY[i] + 3,
                    Theme.TEXT_DIM, true);
        }

        Theme.section(g, font, translate("itemsmith.ui.section.attributes"),
                leftX + 2, attributesCaptionY, leftWidth - 4);
        if (emptyAttributesY >= 0) {
            g.drawString(font, translate("itemsmith.ui.stats.no_attributes"),
                    leftX + 4, emptyAttributesY + 3, Theme.TEXT_MUTE, true);
        }

        Theme.section(g, font, translate("itemsmith.ui.section.enchantments"),
                rightX + 2, enchantCaptionY, rightWidth - 4);
        if (emptyEnchantsY >= 0) {
            g.drawString(font, translate("itemsmith.ui.stats.no_enchantments"),
                    rightX + 4, emptyEnchantsY + 3, Theme.TEXT_MUTE, true);
        }

        Theme.section(g, font, translate("itemsmith.ui.section.add_enchantment"),
                rightX + 2, addEnchantCaptionY, rightWidth - 4);
        if (noMatchY >= 0) {
            g.drawString(font, translate("itemsmith.ui.stats.no_match"),
                    rightX + 4, noMatchY + 3, Theme.TEXT_MUTE, true);
        }

        for (Caption caption : captions) {
            g.drawString(font, caption.text(), caption.x(), caption.y(), caption.color(), true);
        }
    }

    /** Truncates a label to the space it has, so it cannot run under the next control. */
    private static String fit(String text, int width) {
        var font = net.minecraft.client.Minecraft.getInstance().font;
        return font.width(text) <= width - 4 ? text : font.plainSubstrByWidth(text, width - 4);
    }

    // -- helpers -------------------------------------------------------------

    private SmithEditBox numberField(EditorScreen screen, int x, int y, int width,
                                     Integer value, boolean editable,
                                     java.util.function.Consumer<Integer> onChange) {
        SmithEditBox box = new SmithEditBox(screen.fontRef(), x, y, width, FIELD_H,
                Component.literal(""));
        box.setMaxLength(10);
        box.setValue(value == null ? "" : String.valueOf(value));
        box.setEditable(editable);
        box.setFilter(text -> text.matches("\\d{0,9}"));
        box.setResponder(text -> onChange.accept(AppearanceTab.parseIntOrNull(text)));
        return box;
    }

    private static Holder<Attribute> defaultAttribute() {
        return net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE;
    }

    private static Holder<Attribute> cycleAttribute(Holder<Attribute> current) {
        List<Holder.Reference<Attribute>> all = BuiltInRegistries.ATTRIBUTE.holders().toList();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).value() == current.value()) {
                return all.get((i + 1) % all.size());
            }
        }
        return all.get(0);
    }

    private static AttributeModifier.Operation cycleOperation(AttributeModifier.Operation current) {
        AttributeModifier.Operation[] values = AttributeModifier.Operation.values();
        return values[(current.ordinal() + 1) % values.length];
    }

    private static EquipmentSlotGroup cycleSlot(EquipmentSlotGroup current) {
        EquipmentSlotGroup[] values = EquipmentSlotGroup.values();
        return values[(current.ordinal() + 1) % values.length];
    }

    private static String operationLabel(AttributeModifier.Operation operation) {
        return switch (operation) {
            case ADD_VALUE -> "+ val";
            case ADD_MULTIPLIED_BASE -> "% base";
            case ADD_MULTIPLIED_TOTAL -> "% tot";
        };
    }

    private static String slotLabel(EquipmentSlotGroup slot) {
        String name = slot.name().toLowerCase(Locale.ROOT);
        return name.length() <= 8 ? name : name.substring(0, 8);
    }

    /** Drops a trailing ".0" so whole numbers read as whole numbers. */
    private static String trimNumber(double value) {
        return value == Math.floor(value) && !Double.isInfinite(value)
                ? String.valueOf((long) value)
                : java.math.BigDecimal.valueOf(value).setScale(4, java.math.RoundingMode.HALF_UP)
                        .stripTrailingZeros().toPlainString();
    }

    private static Double parseDoubleOrNull(String value) {
        if (value == null || value.isBlank() || "-".equals(value)) return null;
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
