package com.itemsmith.client.tooltip;

import com.itemsmith.compat.TooltipHost;
import com.itemsmith.compat.TooltipHosts;
import com.itemsmith.config.ItemsmithConfig;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.PanelLayout;
import com.itemsmith.visual.LabelStorage;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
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
        // Last of everyone, deliberately. Two things here need the finished list: measuring
        // how wide the window will be, and taking out the rows another tooltip mod added for
        // a head Itemsmith is about to draw itself.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,
                LabelPanels::onGather);
    }

    private static void registerFactories(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(PanelPiece.class, PanelRenderer::new);
    }

    private static void onGather(RenderTooltipEvent.GatherComponents event) {
        if (!ItemsmithConfig.INSTANCE.tooltipsEnabled.get()) {
            TooltipHosts.beginTooltip(null);
            return;
        }

        ItemStack stack = event.getItemStack();
        ItemLabel label = LabelStorage.read(stack);
        if (label == null) {
            TooltipHosts.beginTooltip(null);
            return;
        }

        PanelLayout layout = label.panel();
        if (!layout.decorated()) {
            TooltipHosts.beginTooltip(null);
            return;
        }

        // Another mod may own this window. Simply Tooltips takes the whole description through
        // its own registry and has already been handed it, so there is nothing to add here and
        // adding it anyway is how the name ends up drawn twice inside two frames.
        // Recorded before the window is drawn, because the mixins that keep another mod off
        // a panel it does not own cannot work the answer out for themselves.
        TooltipHosts.beginTooltip(label);
        TooltipHost host = TooltipHosts.owner();

        if (!host.buildsRows()) return;

        // The one line that matters most: prose wraps to this instead of stretching the window.
        event.setMaxWidth(layout.width());

        List<Either<FormattedText, TooltipComponent>> elements = event.getTooltipElements();
        if (elements.isEmpty()) return;

        int accent = label.color();
        List<Component> badges = LabelFacts.of(stack, label).badges(label);

        // Legendary Tooltips puts a turning item model in the list while the tooltip is
        // gathered, wherever it decided. It is a row rather than something painted over the
        // window, so no mixin reaches it -- it is taken out here, and the layout decides
        // whether it comes back and where.
        int modelAt = indexOfForeignModel(elements);
        Either<FormattedText, TooltipComponent> model =
                modelAt < 0 ? null : elements.remove(modelAt);

        // A hand-arranged layout is answerable for every row it has and every row it has
        // not: if it does not ask for the model, the model does not appear, which is how the
        // row is switched off. A preset has never been asked, so it keeps the placement that
        // mod chose -- unless Itemsmith draws a head of its own, the one arrangement that
        // would show two.
        boolean authored = label.layout() != null;
        boolean placed = layout.rows().stream()
                .anyMatch(block -> block.kind() == PanelLayout.Kind.MODEL);

        if (model != null && !placed) {
            if (authored || host.redrawsName()) {
                model = null;
            } else {
                elements.add(Math.min(modelAt, elements.size()), model);
                model = null;
            }
        }

        // Which row is the head, decided once. A model row is a head: it carries the picture
        // and the name beside it, exactly as the mod that draws it does. So when a layout has
        // one, Itemsmith's own head rows stand down -- otherwise both claim the name and
        // whichever loses is left holding a blank row eighteen pixels tall.
        boolean modelIsHead = model != null;
        boolean ourHead = host.redrawsName() && !modelIsHead;

        // The name is drawn by whichever row is the head, and the copy that is drawn is the
        // one taken out of the list. Taking it is the only arrangement in which the name
        // cannot appear twice, whatever any other mod has done to it.
        Component title = stack.getHoverName();
        Either<FormattedText, TooltipComponent> travellingName = null;

        if (modelIsHead) {
            Component beside = takeName(elements, title);
            if (beside != null) travellingName = Either.left(beside);
        } else if (layout.namesItem() && ourHead) {
            Component taken = takeName(elements, title);
            if (taken != null) title = taken;
        }

        // Measured before a single row is added, and from everything already in the list:
        // a panel drawn at its preset's width inside a wider window puts its corner marks and
        // its foot in the middle of the tooltip instead of on its edge.
        int width = widthOf(elements, layout.width());

        List<Either<FormattedText, TooltipComponent>> prologue = new ArrayList<>();
        boolean first = true;
        for (PanelLayout.Block block : layout.prologue()) {
            if (skip(block, badges, ourHead)) continue;
            if (block.kind() == PanelLayout.Kind.MODEL) {
                addModelBlock(prologue, model, travellingName, layout, accent, stack, badges,
                        width);
                model = null;
                travellingName = null;
                continue;
            }

            prologue.add(Either.right(
                    new PanelPiece(block, layout, accent, first, stack, title, badges, width)));
            first = false;
        }
        elements.addAll(0, prologue);

        for (PanelLayout.Block block : layout.epilogue()) {
            if (skip(block, badges, ourHead)) continue;
            if (block.kind() == PanelLayout.Kind.MODEL) {
                addModelBlock(elements, model, travellingName, layout, accent, stack, badges,
                        width);
                model = null;
                travellingName = null;
                continue;
            }

            elements.add(Either.right(
                    new PanelPiece(block, layout, accent, false, stack, title, badges, width)));
        }
    }

    /**
     * Takes the item's name line out of the list and hands it back to be drawn.
     *
     * <p>Two passes, because the name is not always the name. An affixed item is renamed by
     * Apotheosis, and other mods prefix or recolour the title, so matching on what
     * {@code getHoverName} returns finds nothing and leaves the line in place -- which is
     * precisely how the panel came to draw a second, differently worded copy beneath the
     * first. So: the exact wording first, and failing that the first line of text near the
     * top, which is where the game always puts the name and where only pictures inserted by
     * other mods can come before it.</p>
     *
     * @return the line that was removed, or null when there was nothing to take
     */
    private static Component takeName(List<Either<FormattedText, TooltipComponent>> elements,
                                      Component name) {
        String plain = name.getString();
        int reach = Math.min(elements.size(), NAME_SEARCH_DEPTH);

        for (int i = 0; i < reach; i++) {
            FormattedText text = elements.get(i).left().orElse(null);
            if (text != null && plain.equals(text.getString())) return remove(elements, i);
        }

        for (int i = 0; i < reach; i++) {
            if (elements.get(i).left().isPresent()) return remove(elements, i);
        }
        return null;
    }

    /** Removes one element and returns it as a component, when that is what it is. */
    private static Component remove(List<Either<FormattedText, TooltipComponent>> elements,
                                    int index) {
        FormattedText text = elements.remove(index).left().orElse(null);
        return text instanceof Component component ? component : null;
    }

    /**
     * How far down the list the item's own name may have been pushed by another mod.
     *
     * <p>Two, for the fallback pass in particular: a mod may put a picture in front of the
     * name, and Legendary Tooltips does, but nothing puts three lines of text above it. A
     * deeper search would start eating lore.</p>
     */
    private static final int NAME_SEARCH_DEPTH = 2;

    /** The package whose rows Itemsmith rearranges rather than leaves where they land. */
    private static final String LEGENDARY_PACKAGE = "com.anthonyhilyard.legendarytooltips.";

    /**
     * How far the other mod's item model reaches across, so the name beside it starts clear.
     *
     * <p>Its component asks the layout for four pixels and draws twenty-two, in both
     * directions. That works where that mod puts it -- at the top, where the overflow lands in
     * the window's padding and beside the title -- and nowhere else, which is why the name row
     * paired with it is given both the indent and the height it does not declare.</p>
     */
    private static final int FOREIGN_MODEL_WIDTH = 22 + 6;

    /**
     * The model, the room it needs and the name, in that order, as one block.
     *
     * <p>This is what makes the row behave like a thing rather than like two: dragged
     * anywhere in the stack, the picture and the name arrive together with the picture's
     * overflow paid for, and nothing underneath is drawn over.</p>
     */
    private static void addModelBlock(List<Either<FormattedText, TooltipComponent>> into,
                                      Either<FormattedText, TooltipComponent> model,
                                      Either<FormattedText, TooltipComponent> name,
                                      PanelLayout layout, int accent, ItemStack stack,
                                      List<Component> badges, int width) {
        if (model == null) {
            if (name != null) into.add(name);
            return;
        }


        into.add(model);

        // The name goes in a row of Itemsmith's own, ranged past the picture and standing as
        // tall as it: side by side, which is how that mod draws the pair at the top of a
        // tooltip and what makes this read as one thing when it is dragged elsewhere.
        Component beside = name == null ? null : name.left().map(Component.class::cast).orElse(null);
        into.add(Either.right(new PanelPiece(
                PanelLayout.Block.nameBeside(FOREIGN_MODEL_WIDTH),
                layout, accent, false, stack,
                beside == null ? Component.empty() : beside, badges, width)));
    }

    /**
     * Where another tooltip mod put its item model, or -1 when there is none.
     *
     * <p>Found by class name, because Itemsmith does not compile against that mod, and only
     * within its own package so that nothing else in the tooltip is ever at risk. This is the
     * part no mixin can do: the model is a row, added while the tooltip is gathered, so it is
     * already in place by the time anything is drawn and cancelling what draws the frame
     * leaves it exactly where it was.</p>
     *
     * <p>The index matters as much as the row. A layout with no model row is one that has
     * never been asked where the model should go, and the honest answer is to put it back
     * where it was rather than to invent a place for it.</p>
     */
    private static int indexOfForeignModel(
            List<Either<FormattedText, TooltipComponent>> elements) {
        for (int i = 0; i < elements.size(); i++) {
            TooltipComponent component = elements.get(i).right().orElse(null);
            if (component == null) continue;

            if (component.getClass().getName().startsWith(LEGENDARY_PACKAGE)) return i;
        }
        return -1;
    }

    /**
     * How wide this tooltip is going to be.
     *
     * <p>The same sum the game is about to do: a tooltip takes the width of its widest line.
     * Doing it here rather than trusting the preset's number is what puts the panel's edge on
     * the window's edge when another mod contributes something wider -- Apotheosis' row of
     * sockets, most often.</p>
     *
     * <p>Anything that cannot be measured is skipped rather than guessed at. Coming out too
     * narrow draws the panel inside the window, which is the fault being fixed; too wide would
     * draw it outside, which is worse.</p>
     */
    private static int widthOf(List<Either<FormattedText, TooltipComponent>> elements,
                               int atLeast) {
        Font font = net.minecraft.client.Minecraft.getInstance().font;
        int widest = atLeast;

        for (Either<FormattedText, TooltipComponent> element : elements) {
            FormattedText text = element.left().orElse(null);
            if (text != null) {
                widest = Math.max(widest, font.width(text));
                continue;
            }

            TooltipComponent component = element.right().orElse(null);
            if (component == null) continue;

            try {
                widest = Math.max(widest,
                        ClientTooltipComponent.create(component).getWidth(font));
            } catch (Throwable e) {
                // Another mod's component, unhappy at being measured out of turn. Its width
                // is simply not counted.
            }
        }
        return widest;
    }

    /**
     * Rows this tooltip has no use for.
     *
     * <p>A tag row with no tags would still take its height and leave a hole in the panel. A
     * head row goes the same way when another mod is already drawing the picture and the
     * name: keeping it is how an item ends up with two of each, which no amount of care
     * further down can undo.</p>
     */
    private static boolean skip(PanelLayout.Block block, List<Component> badges,
                                boolean ourHead) {
        if (block.kind() == PanelLayout.Kind.BADGES && badges.isEmpty()) return true;

        // A model row is never skipped here. Whether it draws anything depends on there being
        // a model to put back, which is decided where it is placed.
        if (block.kind() == PanelLayout.Kind.MODEL) return false;

        return !ourHead && switch (block.kind()) {
            case ICON_NAME, ICON, NAME -> true;
            default -> false;
        };
    }

}
