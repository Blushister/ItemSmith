package com.itemsmith.client.gui;

import com.itemsmith.client.state.EditorState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

/**
 * Draws the item as it will look in game.
 *
 * <p>The name is a {@link Component} whose gradient is carried by per-character styles, and
 * {@code drawString} honours those styles directly -- so what is drawn here is literally the
 * component the server will be asked to store. No separate rendering path means no way for
 * the preview and the result to disagree.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class TooltipPreview {

    private TooltipPreview() {}

    private static final int LINE_HEIGHT = 10;

    /** Height needed for the given state, so the screen can budget space before drawing. */
    public static int heightFor(EditorState state, int maxLines) {
        int loreLines = Math.min(state.lore().size(), maxLines);
        int effectLine = state.abilities().isEmpty() ? 0 : 9;
        return 8 + LINE_HEIGHT + (loreLines * 9) + effectLine + 8;
    }

    public static void render(GuiGraphics g, Font font, EditorState state,
                              int x, int y, int width, int height, int maxLines) {
        g.fill(x, y, x + width, y + height, Theme.BG_0);
        Theme.sunken(g, x, y, width, height);
        Theme.outline(g, x, y, width, height, Theme.ACCENT_LO);

        // A copper spine down the left edge marks this band as the result, not another form.
        g.fill(x + 1, y + 1, x + 3, y + height - 1, Theme.ACCENT);

        g.drawString(font, Component.translatable("itemsmith.ui.preview").getString(),
                x + 9, y + 4, Theme.TEXT_MUTE, true);

        int itemX = x + 9;
        int itemY = y + 14;
        g.fill(itemX, itemY, itemX + 18, itemY + 18, Theme.SLOT_BG);
        Theme.sunken(g, itemX, itemY, 18, 18);
        g.renderItem(state.original(), itemX + 1, itemY + 1);

        int textX = itemX + 24;
        g.drawString(font, state.nameComponent(), textX, itemY + 1, Theme.TEXT, true);

        List<Component> lore = state.loreComponents();
        int drawn = Math.min(lore.size(), maxLines);
        for (int i = 0; i < drawn; i++) {
            g.drawString(font, lore.get(i), textX, itemY + 12 + i * 9, Theme.TEXT_DIM, true);
        }

        if (lore.size() > drawn) {
            g.drawString(font, "+" + (lore.size() - drawn),
                    textX, itemY + 12 + drawn * 9, Theme.TEXT_MUTE, true);
        }

        renderEffectSummary(g, font, state, textX, itemY + 12 + drawn * 9, x + width - textX - 6);
    }

    /**
     * One line naming the abilities on the item.
     *
     * <p>Abilities are invisible in a vanilla tooltip, so without this the preview would look
     * identical whether the sword explodes or not -- and an event host would have no way to
     * tell, at a glance, that they had actually built anything.</p>
     */
    private static void renderEffectSummary(GuiGraphics g, Font font, EditorState state,
                                            int x, int y, int maxWidth) {
        if (state.abilities().isEmpty()) return;

        StringBuilder summary = new StringBuilder();
        for (var ability : state.abilities()) {
            if (!summary.isEmpty()) summary.append(", ");
            summary.append(ability.summary());
        }

        String text = summary.toString();
        if (font.width(text) > maxWidth) text = font.plainSubstrByWidth(text, maxWidth - 8) + "...";

        g.drawString(font, text, x, y, Theme.ACCENT, true);
    }
}
