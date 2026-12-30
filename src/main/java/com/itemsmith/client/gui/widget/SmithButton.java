package com.itemsmith.client.gui.widget;

import com.itemsmith.client.gui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Copper Patina button.
 *
 * <p>A real {@link AbstractButton} rather than a hand-drawn rectangle, so it keeps tab
 * navigation, Enter/Space activation, the narrator and the keyboard focus ring for free.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class SmithButton extends AbstractButton {

    public enum Variant { NEUTRAL, ACCENT, DANGER }

    private final Variant variant;
    private final Runnable action;

    private SmithButton(int x, int y, int w, int h, Component label, Variant variant, Runnable action) {
        super(x, y, w, h, label);
        this.variant = variant;
        this.action = action;
    }

    public static SmithButton neutral(int x, int y, int w, int h, Component label, Runnable action) {
        return new SmithButton(x, y, w, h, label, Variant.NEUTRAL, action);
    }

    public static SmithButton accent(int x, int y, int w, int h, Component label, Runnable action) {
        return new SmithButton(x, y, w, h, label, Variant.ACCENT, action);
    }

    public static SmithButton danger(int x, int y, int w, int h, Component label, Runnable action) {
        return new SmithButton(x, y, w, h, label, Variant.DANGER, action);
    }

    /** Fluent enable/disable, so a builder chain can end in a permission check. */
    public SmithButton enabled(boolean value) {
        this.active = value;
        return this;
    }

    @Override
    public void onPress() {
        if (active && action != null) action.run();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        boolean hovered = isHovered() && active;

        // The primary action is a filled copper plate with dark text. Giving every button the
        // same outlined treatment is what makes a screen read as a mockup: nothing announces
        // itself as the thing you came here to press.
        int background = switch (variant) {
            case ACCENT -> hovered ? Theme.ACCENT_HI : Theme.ACCENT;
            case DANGER -> hovered ? 0xFF4A211B : Theme.BG_2;
            case NEUTRAL -> hovered ? Theme.BG_3 : Theme.BG_2;
        };
        int border = switch (variant) {
            case ACCENT -> Theme.ACCENT_HI;
            case DANGER -> hovered ? Theme.DANGER : Theme.ACCENT_LO;
            case NEUTRAL -> hovered ? Theme.ACCENT : Theme.ACCENT_LO;
        };
        int text = switch (variant) {
            case ACCENT -> Theme.BG_0;
            case DANGER -> hovered ? 0xFFE07568 : Theme.DANGER;
            case NEUTRAL -> hovered ? Theme.ACCENT_HI : Theme.TEXT;
        };

        if (!active) {
            background = Theme.BG_1;
            border = Theme.LINE;
            text = Theme.TEXT_MUTE;
        }

        g.fill(x, y, x + w, y + h, background);
        if (active) Theme.raised(g, x, y, w, h);
        Theme.outline(g, x, y, w, h, border);

        if (isFocused() && active) {
            Theme.outline(g, x - 1, y - 1, w + 2, h + 2, Theme.ACCENT_HI);
        }

        // Pressing nudges the label down a pixel, so a click is felt as well as seen.
        int press = isHovered() && active && net.minecraft.client.Minecraft.getInstance().mouseHandler
                .isLeftPressed() ? 1 : 0;

        var font = Minecraft.getInstance().font;
        // A narrow column must cut a long name rather than let it run over its neighbour.
        Component shown = getMessage();
        if (font.width(shown) > w - 4) {
            shown = Component.literal(
                    font.plainSubstrByWidth(shown.getString(), w - 4 - font.width("..")) + "..");
        }
        // Dark text on copper takes no shadow: it only smears the letters.
        g.drawString(font, shown, x + (w - font.width(shown)) / 2, y + (h - 8) / 2 + press, text,
                !(active && variant == Variant.ACCENT));
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
