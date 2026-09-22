package com.itemsmith.compat;

import com.itemsmith.Itemsmith;
import com.itemsmith.compat.legendarytooltips.IcebergColours;
import com.itemsmith.compat.simplytooltips.SimplyTooltipsBridge;
import com.itemsmith.config.ItemsmithConfig;
import com.itemsmith.visual.ItemLabel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Decides who draws each item's tooltip, and wires up whoever it is.
 *
 * <p>This exists because of a bug seen on a production pack: an Itemsmith item's name appeared
 * twice, once in Legendary Tooltips' title bar and once in Itemsmith's own head row, inside two
 * nested frames. Neither mod was wrong. Both had simply been told to restyle the same
 * window.</p>
 *
 * <p>So a window gets one owner -- but per item, not per client. The first version chose once
 * at startup and handed every Itemsmith item to whichever tooltip mod was installed, which
 * silently made the whole preset editor pointless on a pack that has one. The item decides,
 * the server's config is the default for items that have no opinion, and
 * {@link TooltipHost#choose} holds the rule and is testable on its own.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class TooltipHosts {

    private TooltipHosts() {}

    /** Resolved once per client: which mods are here, and which of them are usable. */
    private static Boolean simplyReady;
    private static Boolean legendaryReady;

    /**
     * The item whose tooltip is being drawn, and who owns its window.
     *
     * <p>Two mixins and a colour listener all need to know this, and none of them can be
     * handed it: a mixin injector has to match its target's descriptor exactly, and two of the
     * methods worth reaching take a parameter of a type Itemsmith does not compile against. So
     * the answer is recorded when the tooltip is gathered and read a few milliseconds later
     * while it is drawn, both on the render thread, for the same tooltip.</p>
     *
     * <p>It lived in a class named after one of the two mods that read it, which is how a
     * Simply Tooltips bridge came to import a Legendary Tooltips one.</p>
     */
    private static ItemLabel drawing;
    private static TooltipHost owner = TooltipHost.ITEMSMITH;

    /**
     * Who draws this item's window.
     *
     * <p>Called for every tooltip of every item, several times a frame, so the expensive half
     * -- asking the mod list and registering with another mod's API -- is done once and cached,
     * and what happens per item is a field read and an enum comparison.</p>
     */
    public static TooltipHost hostFor(ItemLabel label) {
        TooltipHost.Preference asked = TooltipHost.effective(
                label == null ? null : label.window(), configured());

        return TooltipHost.choose(simplyReady(), legendaryReady(), asked);
    }

    /** True when Simply Tooltips is installed and has accepted Itemsmith's provider. */
    public static boolean simplyReady() {
        if (simplyReady == null) {
            // Set first, then computed: registering hands Simply Tooltips a provider, and the
            // first thing it may do with one is ask it about a stack -- which comes back
            // through here. Answering "not yet" for that one question is right, and beats
            // registering twice.
            simplyReady = false;
            simplyReady = Reflect.modPresent(TooltipHost.SIMPLY_ID)
                    && SimplyTooltipsBridge.register();
        }
        return simplyReady;
    }

    /**
     * True when Legendary Tooltips is installed and Itemsmith can reach its colours.
     *
     * <p>Registering the Iceberg listener here, on the first tooltip, is deliberate: its
     * event keeps listeners in the order they were added, and everything that registers while
     * the game loads has long since done so by the time a tooltip is drawn.</p>
     */
    public static boolean legendaryReady() {
        if (legendaryReady == null) {
            legendaryReady = false;
            legendaryReady = Reflect.modPresent(TooltipHost.LEGENDARY_ID)
                    && IcebergColours.legendaryPresent();

            if (legendaryReady) IcebergColours.register();
        }
        return legendaryReady;
    }

    /** The server's house style, for an item that does not name one. */
    public static TooltipHost.Preference configured() {
        try {
            return ItemsmithConfig.INSTANCE.tooltipHost.get();
        } catch (Throwable e) {
            // Asked before the config loaded, which is a state this must survive rather than
            // crash the first tooltip of the session over.
            return TooltipHost.Preference.ITEMSMITH;
        }
    }

    /**
     * Records whose tooltip is about to be drawn.
     *
     * <p>Called for every tooltip, including the ones Itemsmith has nothing to do with, so
     * that the answer is never left over from the last item that did.</p>
     */
    public static void beginTooltip(ItemLabel label) {
        drawing = label != null && label.panel().decorated() ? label : null;
        owner = drawing == null ? TooltipHost.ITEMSMITH : hostFor(drawing);
    }

    /** The label of the tooltip being drawn, or null when it is not an Itemsmith one. */
    public static ItemLabel drawing() {
        return drawing;
    }

    /** Who owns the window being drawn. Meaningless unless {@link #drawing()} is non-null. */
    public static TooltipHost owner() {
        return owner;
    }

    /**
     * True when Itemsmith is arranging the rows of the window being drawn.
     *
     * <p>Which makes another mod's idea of where the title ends wrong. Legendary Tooltips
     * draws a separator under what it counts as the title lines, counting from the top, and
     * a stack that has had a picture or a tag moved above the name puts that count out -- so
     * the line lands across an attribute halfway down. It is asked to leave the separator to
     * the panel, which is drawing its own rules anyway.</p>
     */
    public static boolean arrangesRows() {
        return drawing != null;
    }

    /**
     * True when another tooltip mod must keep its frame off the window being drawn.
     *
     * <p>Which is whenever this one belongs to Itemsmith and was not handed to that mod. An
     * item that chose it is one Itemsmith wants framed, and says so by not interfering.</p>
     */
    public static boolean suppressesForeignFrame() {
        return drawing != null && owner != TooltipHost.LEGENDARY_TOOLTIPS;
    }
}
