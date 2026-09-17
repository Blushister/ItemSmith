package com.itemsmith.client.gui.widget;

import com.itemsmith.client.gui.Theme;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.function.IntConsumer;

/**
 * One 0-255 colour channel.
 *
 * <p>Built on {@link AbstractWidget} rather than {@code AbstractSliderButton}, whose
 * {@code renderWidget} is final and would force the vanilla stone-button look. The track
 * fills with copper up to the handle, so the three sliders read together as a colour mix
 * instead of three identical grey bars.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ChannelSlider extends AbstractWidget {

    private static final int MAX = 255;
    private static final int HANDLE_W = 3;

    private final String caption;
    private final IntConsumer onChange;
    private int channel;

    public ChannelSlider(int x, int y, int w, int h, String caption, int value, IntConsumer onChange) {
        super(x, y, w, h, Component.literal(caption));
        this.caption = caption;
        this.channel = Mth.clamp(value, 0, MAX);
        this.onChange = onChange;
        updateMessage();
    }

    public int channelValue() {
        return channel;
    }

    /** Moves the handle from outside -- used when the hex field or a swatch sets the colour. */
    public void setChannelValue(int value) {
        this.channel = Mth.clamp(value, 0, MAX);
        updateMessage();
    }

    private void updateMessage() {
        setMessage(Component.literal(caption + "  " + channel));
    }

    private void setFromMouse(double mouseX) {
        int track = Math.max(1, getWidth() - HANDLE_W - 2);
        double ratio = (mouseX - (getX() + 1)) / track;
        apply((int) Math.round(Mth.clamp(ratio, 0.0D, 1.0D) * MAX));
    }

    private void apply(int value) {
        int clamped = Mth.clamp(value, 0, MAX);
        if (clamped == channel) return;
        channel = clamped;
        updateMessage();
        onChange.accept(channel);
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        setFromMouse(mouseX);
    }

    @Override
    public void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        setFromMouse(mouseX);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Arrow keys nudge by one, Shift by ten -- the only way to land on an exact value
        // without typing it into the hex field.
        int step = net.minecraft.client.gui.screens.Screen.hasShiftDown() ? 10 : 1;

        if (keyCode == InputConstants.KEY_LEFT) {
            apply(channel - step);
            return true;
        }
        if (keyCode == InputConstants.KEY_RIGHT) {
            apply(channel + step);
            return true;
        }
        return false;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        boolean highlighted = isHovered() || isFocused();
        g.fill(x, y, x + w, y + h, Theme.SLOT_BG);
        Theme.sunken(g, x, y, w, h);

        int track = Math.max(1, w - HANDLE_W - 2);
        int handleX = x + 1 + (int) Math.round(track * (channel / (double) MAX));

        if (handleX > x + 1) {
            g.fill(x + 1, y + 1, handleX, y + h - 1, Theme.accentTint(0x55));
        }

        int handleColor = active ? (highlighted ? Theme.ACCENT_HI : Theme.ACCENT) : Theme.TEXT_MUTE;
        g.fill(handleX, y + 1, handleX + HANDLE_W, y + h - 1, handleColor);
        if (active) Theme.raised(g, handleX, y + 1, HANDLE_W, h - 2);

        Theme.outline(g, x, y, w, h, highlighted ? Theme.ACCENT : Theme.ACCENT_LO);

        var font = Minecraft.getInstance().font;
        g.drawString(font, getMessage(), x + 5, y + (h - 8) / 2,
                active ? Theme.TEXT : Theme.TEXT_MUTE, false);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
    }
}
