package com.itemsmith.client.tooltip;

import com.itemsmith.visual.PanelLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * One row of a panel, handed to the vanilla layout as a component.
 *
 * <p>Vanilla lays a tooltip out as a column and asks each component for its size, so a panel
 * is not painted over the window afterwards -- it is made of components that happen to draw
 * rectangles instead of text. That is what keeps the head, the rules and the body aligned
 * however long the text runs.</p>
 *
 * <p>The top corner marks ride on whichever row happens to be first, because a component only
 * knows where it sits, not where the window starts. {@code topEdge} is how it is told.</p>
 *
 * <p>{@code width} is the width of the window this row will be drawn in, which is not the
 * width its preset asked for. A tooltip is as wide as its widest line, and another mod's row
 * can be wider than any preset -- so the number is measured when the tooltip is gathered and
 * carried here, because by the time a component draws, it can no longer find out.</p>
 */
public record PanelPiece(PanelLayout.Block block, PanelLayout layout, int accent, boolean topEdge,
                         ItemStack icon, Component title, List<Component> badges, int width)
        implements TooltipComponent {

    public PanelPiece {
        badges = badges == null ? List.of() : List.copyOf(badges);
        title = title == null ? Component.empty() : title;
        icon = icon == null ? ItemStack.EMPTY : icon;
    }
}
