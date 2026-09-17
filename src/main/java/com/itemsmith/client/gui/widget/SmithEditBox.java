package com.itemsmith.client.gui.widget;

import com.itemsmith.client.gui.Theme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Text field in the Copper Patina style, with its text optically centred.
 *
 * <p>Vanilla draws the text at {@code y + (h - 8) / 2}, which is mathematically centred but
 * reads as slightly high because Minecraft's font has a taller ascender than descender. The
 * extra pixel below fixes that without moving the frame.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class SmithEditBox extends EditBox {

    private static final float BASELINE_CORRECTION = 1.0f;

    private static final int INSET = 2;

    /**
     * Takes the rectangle the layout wants the field to occupy, frame included.
     *
     * <p>The text area is inset by {@link #INSET} on every side so the drawn frame lands
     * exactly on the requested bounds. Drawing the frame outside them instead -- the obvious
     * shortcut -- makes a field quietly two pixels wider than the layout believes, which is
     * how neighbouring controls end up touching.</p>
     */
    public SmithEditBox(Font font, int x, int y, int width, int height, Component placeholder) {
        super(font, x + INSET, y + INSET, width - INSET * 2, height - INSET * 2, placeholder);
        setBordered(false);
        setTextColor(Theme.TEXT);
        setTextColorUneditable(Theme.TEXT_MUTE);
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!isVisible()) return;

        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        int outerX = x - INSET;
        int outerY = y - INSET;
        int outerW = w + INSET * 2;
        int outerH = h + INSET * 2;

        g.fill(outerX, outerY, outerX + outerW, outerY + outerH, Theme.SLOT_BG);
        Theme.sunken(g, outerX, outerY, outerW, outerH);
        Theme.outline(g, outerX, outerY, outerW, outerH,
                isFocused() ? Theme.ACCENT_HI : Theme.ACCENT_LO);

        // A focused field gets a second, brighter ring: with a dozen fields on screen the
        // caret alone is not enough to find where you are typing.
        if (isFocused()) {
            Theme.outline(g, outerX - 1, outerY - 1, outerW + 2, outerH + 2, Theme.accentTint(0x60));
        }

        float dy = (h - 8) / 2.0f + BASELINE_CORRECTION;
        g.pose().pushPose();
        g.pose().translate(0.0f, dy, 0.0f);
        super.renderWidget(g, mouseX, mouseY - (int) dy, partialTick);
        g.pose().popPose();
    }
}
