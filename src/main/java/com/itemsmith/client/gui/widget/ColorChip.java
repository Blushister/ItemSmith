package com.itemsmith.client.gui.widget;

import com.itemsmith.client.color.GradientBuilder;
import com.itemsmith.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The colour of one editable field, shown as a chip and used to select it.
 *
 * <p>Clicking a chip points the colour workshop at that field. The chip paints the field's
 * own stops as vertical bands, so a gradient is recognisable at a glance -- which is the
 * only way to tell three coloured lore lines apart without reading them.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ColorChip extends AbstractButton {

    private final Supplier<List<Integer>> stops;
    private final BooleanSupplier isTarget;
    private final Runnable onSelect;

    public ColorChip(int x, int y, int w, int h, Supplier<List<Integer>> stops,
                     BooleanSupplier isTarget, Runnable onSelect) {
        super(x, y, w, h, Component.translatable("itemsmith.ui.colour.target"));
        this.stops = stops;
        this.isTarget = isTarget;
        this.onSelect = onSelect;
    }

    @Override
    public void onPress() {
        if (active) onSelect.run();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        List<Integer> current = stops.get();
        if (current.isEmpty()) {
            // No colour set: a muted slash reads as "inherits" rather than as black.
            g.fill(x, y, x + w, y + h, Theme.BG_2);
            g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, Theme.TEXT_MUTE);
        } else {
            List<Integer> bands = GradientBuilder.interpolate(current, Math.max(1, h - 2));
            for (int i = 0; i < bands.size(); i++) {
                g.fill(x + 1, y + 1 + i, x + w - 1, y + 2 + i, 0xFF000000 | bands.get(i));
            }
        }

        int border = isTarget.getAsBoolean() ? Theme.ACCENT_HI
                : (isHovered() || isFocused() ? Theme.ACCENT : Theme.ACCENT_LO);
        Theme.outline(g, x, y, w, h, border);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
