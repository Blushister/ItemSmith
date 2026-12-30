package com.itemsmith.client.gui.widget;

import com.itemsmith.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** One shape to choose, shown as the item would look wearing it. */
@OnlyIn(Dist.CLIENT)
public final class SkinCell extends AbstractButton {

    private final ItemStack icon;
    private final boolean chosen;
    private final Runnable action;

    public SkinCell(int x, int y, int size, ItemStack icon, Component name,
                    boolean chosen, Runnable action) {
        super(x, y, size, size, name);
        this.icon = icon;
        this.chosen = chosen;
        this.action = action;
    }

    @Override
    public void onPress() {
        action.run();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int size = getWidth();

        g.fill(x, y, x + size, y + size, isHovered() && active ? Theme.BG_3 : Theme.SLOT_BG);
        Theme.sunken(g, x, y, size, size);

        // Clipped to the cell: a server's model may be far wider than the shipped ones.
        float scale = (size - 6) / 16.0F;
        g.enableScissor(x + 1, y + 1, x + size - 1, y + size - 1);
        g.pose().pushPose();
        g.pose().translate(x + size / 2.0F, y + size / 2.0F, 150.0F - 150.0F * scale);
        g.pose().scale(scale, scale, scale);
        g.renderItem(icon, -8, -8);
        g.pose().popPose();
        g.disableScissor();

        if (chosen || isFocused()) {
            Theme.outline(g, x, y, size, size, Theme.ACCENT);
            Theme.outline(g, x + 1, y + 1, size - 2, size - 2, Theme.ACCENT);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
