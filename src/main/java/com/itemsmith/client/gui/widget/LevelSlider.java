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

import java.util.Locale;
import java.util.function.Consumer;

/**
 * A strength, between two bounds, shown as a proportion.
 *
 * <p>Affix levels were a text field taking numbers like {@code 0.75} out of a range of nought
 * to two, which is a demand that the person editing already know what an affix level means.
 * The same value as a filled bar reading "38%" says the only thing that matters: how far up
 * this affix is turned.</p>
 *
 * <p>Separate from {@link ChannelSlider} rather than a rename of it: that one paints its track
 * in the channel's own colour so three of them read as a colour mix, which is a behaviour this
 * has no use for and would have to carry.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class LevelSlider extends AbstractWidget {

    private static final int HANDLE_W = 3;

    /** Nudges per arrow press, as a fraction of the range. Shift takes bigger steps. */
    private static final float STEP = 0.01F;
    private static final float BIG_STEP = 0.10F;

    private final float min;
    private final float max;
    private final Consumer<Float> onChange;
    private float level;

    public LevelSlider(int x, int y, int w, int h,
                       float min, float max, float value, Consumer<Float> onChange) {
        super(x, y, w, h, Component.empty());
        this.min = min;
        this.max = max;
        this.level = Mth.clamp(value, min, max);
        this.onChange = onChange;
        updateMessage();
    }

    public float level() {
        return level;
    }

    /** Where the handle sits, as nought to one across the track. */
    private float ratio() {
        return max <= min ? 0.0F : (level - min) / (max - min);
    }

    private void updateMessage() {
        setMessage(Component.literal(
                String.format(Locale.ROOT, "%d%%", Math.round(ratio() * 100))));
    }

    private void setFromMouse(double mouseX) {
        int track = Math.max(1, getWidth() - HANDLE_W - 2);
        double across = (mouseX - (getX() + 1)) / track;
        apply(min + (float) Mth.clamp(across, 0.0D, 1.0D) * (max - min));
    }

    private void apply(float value) {
        float clamped = Mth.clamp(value, min, max);
        if (clamped == level) return;

        level = clamped;
        updateMessage();
        onChange.accept(level);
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
        float step = (net.minecraft.client.gui.screens.Screen.hasShiftDown() ? BIG_STEP : STEP)
                * (max - min);

        if (keyCode == InputConstants.KEY_LEFT) {
            apply(level - step);
            return true;
        }
        if (keyCode == InputConstants.KEY_RIGHT) {
            apply(level + step);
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
        int handleX = x + 1 + Math.round(track * ratio());

        if (handleX > x + 1) {
            g.fill(x + 1, y + 1, handleX, y + h - 1, Theme.accentTint(0x55));
        }

        int handleColor = active ? (highlighted ? Theme.ACCENT_HI : Theme.ACCENT) : Theme.TEXT_MUTE;
        g.fill(handleX, y + 1, handleX + HANDLE_W, y + h - 1, handleColor);
        if (active) Theme.raised(g, handleX, y + 1, HANDLE_W, h - 2);

        Theme.outline(g, x, y, w, h, highlighted ? Theme.ACCENT : Theme.ACCENT_LO);

        var font = Minecraft.getInstance().font;
        int textX = x + w - font.width(getMessage()) - 4;
        g.drawString(font, getMessage(), textX, y + (h - 8) / 2,
                active ? Theme.TEXT : Theme.TEXT_MUTE, false);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
    }
}
