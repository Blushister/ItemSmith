package com.itemsmith.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/** The item as it is being made: large, with its tooltip underneath. */
@OnlyIn(Dist.CLIENT)
final class ItemStage {

    private static final int LINE = 10;
    private static final int PAD = 5;

    private ItemStage() {}

    static void render(GuiGraphics g, Font font, ItemStack stack, int x, int y, int width, int height) {
        if (stack.isEmpty() || height < 40) return;

        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Component line : Screen.getTooltipFromItem(Minecraft.getInstance(), stack)) {
            lines.addAll(font.split(line, width - PAD * 2));
        }

        // The tooltip takes what it needs, up to half; the item keeps the rest.
        int tooltip = lines.isEmpty() ? 0 : Math.min(height / 2, lines.size() * LINE + PAD * 2);
        int stage = height - (tooltip == 0 ? 0 : tooltip + 4);

        g.fill(x, y, x + width, y + stage, Theme.SLOT_BG);
        Theme.sunken(g, x, y, width, stage);
        Theme.outline(g, x, y, width, stage, Theme.ACCENT_LO);

        float scale = (Math.min(width, stage) - 16) / 16.0F;
        g.enableScissor(x + 1, y + 1, x + width - 1, y + stage - 1);
        g.pose().pushPose();
        // renderItem lifts by 150, which the scale would multiply past the far plane.
        g.pose().translate(x + width / 2.0F, y + stage / 2.0F, 150.0F - 150.0F * scale);
        g.pose().scale(scale, scale, scale);
        g.renderItem(stack, -8, -8);
        g.pose().popPose();
        g.disableScissor();

        if (tooltip == 0) return;

        int top = y + stage + 4;
        g.fill(x, top, x + width, top + tooltip, 0xF0100010);
        Theme.outline(g, x + 1, top + 1, width - 2, tooltip - 2, 0xFF5A2CA0);

        g.enableScissor(x + 2, top + 2, x + width - 2, top + tooltip - 2);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), x + PAD, top + PAD + i * LINE, Theme.TEXT, true);
        }
        g.disableScissor();
    }
}
