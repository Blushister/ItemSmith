package com.itemsmith.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * The frame the two journal screens share.
 *
 * <p>The list and the detail view are one tool seen from two distances, so the header, the
 * footer rule and the way an item id becomes an icon are written once. Divergence between
 * them would read as two different features.</p>
 */
@OnlyIn(Dist.CLIENT)
final class JournalChrome {

    private JournalChrome() {}

    /** Title on the left, a summary on the right, a copper rule underneath. */
    static void header(GuiGraphics g, Font font, int x, int y, int width, int height,
                       String title, String note) {
        g.fill(x + 1, y + 1, x + width - 1, y + height, Theme.BG_3);
        Theme.sunken(g, x + 1, y + 1, width - 2, height - 1);
        g.fill(x + 1, y + height, x + width - 1, y + height + 1, Theme.ACCENT);

        g.drawString(font, title, x + 8, y + 7, Theme.ACCENT_HI, true);

        if (!note.isEmpty()) {
            g.drawString(font, note, x + width - 8 - font.width(note), y + 7, Theme.TEXT_MUTE, true);
        }
    }

    static void footer(GuiGraphics g, int x, int y, int width, int height) {
        g.fill(x + 1, y, x + width - 1, y + height - 1, Theme.BG_0);
        g.fill(x + 1, y, x + width - 1, y + 1, Theme.ACCENT_LO);
    }

    /** The item an id names, or empty when the id belongs to a mod that is no longer here. */
    static ItemStack iconOf(String itemId) {
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return ItemStack.EMPTY;

        return new ItemStack(BuiltInRegistries.ITEM.get(id));
    }

    static String shortId(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }
}
