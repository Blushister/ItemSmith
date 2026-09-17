package com.itemsmith.client.gui.widget;

import com.itemsmith.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.function.IntConsumer;

/** One colour of the palette: a filled square that reports its RGB when clicked. */
@OnlyIn(Dist.CLIENT)
public final class ColorSwatch extends AbstractButton {

    private final int rgb;
    private final IntConsumer onPick;
    private boolean selected;

    public ColorSwatch(int x, int y, int size, int rgb, IntConsumer onPick) {
        super(x, y, size, size, Component.literal(String.format("#%06X", rgb)));
        this.rgb = rgb;
        this.onPick = onPick;
    }

    public ColorSwatch selected(boolean value) {
        this.selected = value;
        return this;
    }

    @Override
    public void onPress() {
        if (active) onPick.accept(rgb);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        g.fill(x, y, x + w, y + h, 0xFF000000 | rgb);

        // The border is the only affordance a flat square has: dark by default, copper on
        // hover, bright when this is the colour currently applied.
        int border = Theme.BG_0;
        if (selected) border = Theme.ACCENT_HI;
        else if (isHovered() || isFocused()) border = Theme.ACCENT;

        Theme.outline(g, x, y, w, h, border);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
