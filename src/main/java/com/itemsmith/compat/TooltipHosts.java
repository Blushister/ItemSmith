package com.itemsmith.compat;

import com.itemsmith.Itemsmith;
import com.itemsmith.compat.legendarytooltips.LegendaryTooltipsBridge;
import com.itemsmith.compat.simplytooltips.SimplyTooltipsBridge;
import com.itemsmith.config.ItemsmithConfig;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Decides once who draws Itemsmith's tooltips, and wires up whoever it is.
 *
 * <p>This exists because of a bug seen on a production pack: an Itemsmith item's name appeared
 * twice, once in Legendary Tooltips' title bar and once in Itemsmith's own head row, inside two
 * nested frames. Neither mod was wrong. Both had simply been told to restyle the same
 * window.</p>
 *
 * <p>So the window gets one owner. {@link TooltipHost#choose} holds the rule and is testable
 * on its own; everything here is the part that has a game around it -- reading the config,
 * asking the mod list, and registering with whichever mod won.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class TooltipHosts {

    private TooltipHosts() {}

    private static TooltipHost current;

    /**
     * Who owns the tooltip window.
     *
     * <p>Resolved on the first tooltip rather than at client start, because the config file is
     * read after mod construction and a preference read too early is silently the default.
     * After that it is a field read, which matters: this is asked for every tooltip of every
     * item, several times a frame.</p>
     */
    public static TooltipHost current() {
        if (current != null) return current;

        boolean simply = Reflect.modPresent(TooltipHost.SIMPLY_ID);
        boolean legendary = Reflect.modPresent(TooltipHost.LEGENDARY_ID);

        current = TooltipHost.choose(simply, legendary, preference());

        // Registering here rather than at client start for the same reason: by the first
        // tooltip every mod has finished loading, and Simply Tooltips' registry exists.
        if (current == TooltipHost.SIMPLY_TOOLTIPS && !SimplyTooltipsBridge.register()) {
            // Their API moved. Better our own panel than a tooltip nobody draws.
            current = TooltipHost.choose(false, legendary, preference());
        }
        if (current == TooltipHost.LEGENDARY_TOOLTIPS && !LegendaryTooltipsBridge.available()) {
            current = TooltipHost.ITEMSMITH;
        }

        Itemsmith.LOGGER.info("[Itemsmith] Tooltips drawn by: {}.", current);
        return current;
    }

    private static TooltipHost.Preference preference() {
        try {
            return ItemsmithConfig.INSTANCE.tooltipHost.get();
        } catch (Throwable e) {
            // Asked before the config loaded, which is a state this must survive rather than
            // crash the first tooltip of the session over.
            return TooltipHost.Preference.AUTO;
        }
    }

    /** True when Itemsmith should draw the panel itself. */
    public static boolean drawOurOwnPanel() {
        return current().drawsOwnPanel();
    }

    /** Forgets the decision, so a config change takes effect without a restart. */
    public static void forget() {
        current = null;
    }
}
