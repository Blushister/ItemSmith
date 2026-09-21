package com.itemsmith.client.tooltip;

import com.itemsmith.compat.TooltipHost;
import com.itemsmith.compat.TooltipHosts;
import com.itemsmith.compat.legendarytooltips.LegendaryTooltipsBridge;
import com.itemsmith.config.ItemsmithConfig;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.PanelLayout;
import com.itemsmith.visual.LabelStorage;
import com.mojang.datafixers.util.Either;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a themed item's tooltip into a panel.
 *
 * <p>Vanilla hands every tooltip through one event with the elements already gathered and a
 * maximum width still open, which is the whole opportunity. Setting the width is what makes
 * lore wrap as prose instead of running off the screen, and the elements list is where a
 * preset's rows can be slid in above and below the text.</p>
 *
 * <p>Two rules keep this from becoming everyone else's problem. It leaves immediately unless
 * the stack carries an Itemsmith label with a decorated preset, so every other item in the
 * game is untouched at the cost of one component lookup. And it never removes anything it did
 * not put there, except the name line, which a preset redraws in a row of its own.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class LabelPanels {

    private LabelPanels() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(LabelPanels::registerFactories);
        NeoForge.EVENT_BUS.addListener(LabelPanels::onGather);
    }

    private static void registerFactories(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(PanelPiece.class, PanelRenderer::new);
    }

    private static void onGather(RenderTooltipEvent.GatherComponents event) {
        if (!ItemsmithConfig.INSTANCE.tooltipsEnabled.get()) {
            LegendaryTooltipsBridge.owns(null);
            return;
        }

        ItemStack stack = event.getItemStack();
        ItemLabel label = LabelStorage.read(stack);
        if (label == null) {
            LegendaryTooltipsBridge.owns(null);
            return;
        }

        PanelLayout layout = label.panel();
        if (!layout.decorated()) {
            LegendaryTooltipsBridge.owns(null);
            return;
        }

        // Another mod may own this window. Simply Tooltips takes the whole description through
        // its own registry and has already been handed it, so there is nothing to add here and
        // adding it anyway is how the name ends up drawn twice inside two frames.
        TooltipHost host = TooltipHosts.hostFor(label);

        // Said before the window is drawn, because the mixin that stops Legendary Tooltips
        // drawing over a panel it does not own cannot work the answer out for itself.
        LegendaryTooltipsBridge.owns(label);

        if (!host.buildsRows()) return;

        // The one line that matters most: prose wraps to this instead of stretching the window.
        event.setMaxWidth(layout.width());

        List<Either<FormattedText, TooltipComponent>> elements = event.getTooltipElements();
        if (elements.isEmpty()) return;

        int accent = label.color();
        Component title = stack.getHoverName();
        List<Component> badges = LabelFacts.of(stack, label).badges(label);

        // The name is redrawn by whichever row the layout gives it, so the game's own copy
        // has to go. Found by what it says rather than by its position: Legendary Tooltips
        // puts a spinning item model in front of it, and the old check -- element zero, and
        // only if it is text -- then quietly matched nothing and left the name to be drawn
        // twice, once by the game and once by us.
        if (layout.namesItem() && host.redrawsName()) removeName(elements, stack.getHoverName());

        List<Either<FormattedText, TooltipComponent>> prologue = new ArrayList<>();
        boolean first = true;
        for (PanelLayout.Block block : layout.prologue()) {
            if (skip(block, badges)) continue;
            prologue.add(Either.right(
                    new PanelPiece(block, layout, accent, first, stack, title, badges)));
            first = false;
        }
        elements.addAll(0, prologue);

        for (PanelLayout.Block block : layout.epilogue()) {
            if (skip(block, badges)) continue;
            elements.add(Either.right(
                    new PanelPiece(block, layout, accent, false, stack, title, badges)));
        }
    }

    /**
     * Takes the game's own name line out, wherever another mod has pushed it to.
     *
     * <p>Every copy near the top, not just the first. A tooltip carrying the item's name twice
     * before Itemsmith has drawn anything is already wrong, and removing one of the two leaves
     * exactly the duplicate this exists to prevent -- which is what it did.</p>
     *
     * <p>Only the first few entries are searched. Lore can repeat a name, and a tooltip that
     * loses a line of the item's story because it happened to match the title is a worse
     * failure than the one being fixed.</p>
     */
    private static void removeName(List<Either<FormattedText, TooltipComponent>> elements,
                                   Component name) {
        String plain = name.getString();

        for (int i = Math.min(elements.size(), NAME_SEARCH_DEPTH) - 1; i >= 0; i--) {
            FormattedText text = elements.get(i).left().orElse(null);
            if (text != null && plain.equals(text.getString())) elements.remove(i);
        }
    }

    /** How far down the list the item's own name may have been pushed by another mod. */
    private static final int NAME_SEARCH_DEPTH = 4;

    /** A tag row with no tags would still take its height, leaving a hole in the panel. */
    private static boolean skip(PanelLayout.Block block, List<Component> badges) {
        return block.kind() == PanelLayout.Kind.BADGES && badges.isEmpty();
    }

}
