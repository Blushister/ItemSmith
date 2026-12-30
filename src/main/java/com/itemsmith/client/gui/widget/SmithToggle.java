package com.itemsmith.client.gui.widget;

import com.itemsmith.client.gui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * An on/off switch.
 *
 * <p>Replaces the wide text buttons that used to read "On" or "Default". A button labelled
 * with its own state is ambiguous in a way a switch never is: you cannot tell whether the
 * word is the current value or the thing clicking will do. The knob position answers that
 * before the label is read.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class SmithToggle extends AbstractButton {

    private static final int TRACK_W = 22;

    private final BooleanSupplier state;
    private final Consumer<Boolean> onToggle;

    public SmithToggle(int x, int y, int width, int height,
                       BooleanSupplier state, Consumer<Boolean> onToggle) {
        super(x, y, width, height, Component.empty());
        this.state = state;
        this.onToggle = onToggle;
    }

    /** Fluent enable/disable, so a builder chain can end in a permission check. */
    public SmithToggle enabled(boolean value) {
        this.active = value;
        return this;
    }

    @Override
    public void onPress() {
        if (active) onToggle.accept(!state.getAsBoolean());
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean on = state.getAsBoolean();
        int x = getX();
        int y = getY();
        int h = getHeight();

        int trackY = y + (h - 10) / 2;
        int trackColor = !active ? Theme.BG_1 : on ? Theme.ACCENT_LO : Theme.SLOT_BG;

        g.fill(x, trackY, x + TRACK_W, trackY + 10, trackColor);
        Theme.sunken(g, x, trackY, TRACK_W, 10);

        int border = !active ? Theme.LINE
                : isHovered() || isFocused() ? Theme.ACCENT_HI : Theme.ACCENT_LO;
        Theme.outline(g, x, trackY, TRACK_W, 10, border);

        // The knob sits right when on, left when off -- position carries the state, colour
        // only reinforces it, so it still reads for a colour-blind user.
        int knobX = on ? x + TRACK_W - 10 : x + 1;
        int knobColor = !active ? Theme.TEXT_MUTE : on ? Theme.ACCENT_HI : Theme.TEXT_DIM;

        g.fill(knobX, trackY + 1, knobX + 9, trackY + 9, knobColor);
        if (active) Theme.raised(g, knobX, trackY + 1, 9, 8);

        var font = Minecraft.getInstance().font;
        String label = Component.translatable(on
                ? "itemsmith.ui.toggle.on" : "itemsmith.ui.toggle.off").getString();

        // In a narrow column the knob says it on its own, rather than half a word.
        if (TRACK_W + 5 + font.width(label) > getWidth() + 4) return;

        g.drawString(font, label, x + TRACK_W + 5, y + (h - 8) / 2,
                !active ? Theme.TEXT_MUTE : on ? Theme.TEXT : Theme.TEXT_MUTE, true);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
