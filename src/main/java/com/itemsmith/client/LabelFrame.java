package com.itemsmith.client;

import com.itemsmith.ability.AbilityStorage;
import com.itemsmith.config.ItemsmithConfig;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.LabelStorage;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Recolours the tooltip's own window.
 *
 * <p>The purple box is the most recognisable thing about a Minecraft tooltip, and every item
 * in the game shares it. Giving one item its own border is a stronger signal than anything
 * that can be written inside the box -- it is noticed before a single word is read.</p>
 *
 * <p>Off unless the item asks for it. A server where every reward repaints the tooltip is a
 * server where none of them stands out.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class LabelFrame {

    private LabelFrame() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(LabelFrame::onColour);
    }

    private static void onColour(RenderTooltipEvent.Color event) {
        if (!ItemsmithConfig.INSTANCE.tooltipsEnabled.get()) return;

        // The same cheap gate as everywhere else: this fires for every tooltip drawn, and
        // almost none of them belong to an item the editor has touched.
        if (!AbilityStorage.mayHaveAbilities(event.getItemStack())) return;

        ItemLabel label = LabelStorage.read(event.getItemStack());
        if (label == null) return;

        // Only when Itemsmith owns this item's window. Another mod paints its own background
        // and border, and a second opinion on those colours is a frame drawn over a frame --
        // when one of them is drawing, the colours reach it through its own door instead.
        if (!com.itemsmith.compat.TooltipHosts.hostFor(label).drawsOwnPanel()) return;

        com.itemsmith.visual.PanelLayout layout = label.panel();
        if (layout.decorated()) {
            // A preset that draws a panel brings the window it was designed for. Leaving
            // that to a separate toggle put the ornaments in Minecraft's purple box, which
            // read as vanilla with decorations rather than as something else.
            event.setBackground(layout.background(label.color()));
            event.setBorderStart(layout.borderStart(label.color()));
            event.setBorderEnd(layout.borderEnd(label.color()));
        }

        // An explicit choice still wins over the preset's.
        if (!label.frame()) return;

        event.setBackground(label.background());

        // The border is a gradient in vanilla, top edge to bottom. Fading the accent toward a
        // darker version of itself keeps that depth instead of flattening the box.
        event.setBorderStart(0xFF000000 | label.border());
        event.setBorderEnd(0xFF000000 | darken(label.border()));
    }

    private static int darken(int rgb) {
        int r = ((rgb >> 16) & 0xFF) / 2;
        int g = ((rgb >> 8) & 0xFF) / 2;
        int b = (rgb & 0xFF) / 2;
        return (r << 16) | (g << 8) | b;
    }
}
