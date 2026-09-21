package com.itemsmith.compat.simplytooltips;

import com.itemsmith.compat.Reflect;
import com.itemsmith.visual.ItemLabel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.lang.reflect.Constructor;
import java.util.List;

/**
 * Rebuilds one of Simply Tooltips' theme definitions with Itemsmith's colours in it.
 *
 * <p>Split out of the mixin beside it so that the mixin stays four lines of intent and the
 * fiddly half -- finding a record's constructor and reading back six accessors -- sits where
 * it can be read on its own. Nothing here knows it is being called from a mixin.</p>
 *
 * <p>Two fields are replaced and five are kept. The colours and the border are what the item
 * has an opinion about; the motif, the two animation styles, the item frame's shape and the
 * custom text keys are Simply Tooltips' own design decisions and carrying them through is what
 * keeps an Itemsmith item looking like it belongs in that mod's window rather than like
 * something pasted into it.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class SimplyTooltipsThemes {

    private SimplyTooltipsThemes() {}

    private static final String DEFINITION = "net.sweenus.simplytooltips.api.ThemeDefinition";
    private static final String THEME = "net.sweenus.simplytooltips.api.TooltipTheme";
    private static final String BORDERS = "net.sweenus.simplytooltips.api.TooltipBorderStyle";

    /** Their record's seven components, in order, so a rebuild puts them all back. */
    private static final String[] COMPONENTS =
            {"colors", "motif", "border", "itemAnimStyle", "titleAnimStyle", "itemBorderShape",
             "customTextKeys"};

    /**
     * The same theme definition, wearing this item's colours and border.
     *
     * <p>Which item this is comes from the tooltip that was just gathered rather than from a
     * parameter, because the method being intercepted takes an argument of a type Itemsmith
     * does not compile against and a mixin handler must match the descriptor exactly.</p>
     *
     * @param definition what Simply Tooltips resolved on its own; may be null
     * @return a replacement, or null to leave their answer alone
     */
    public static Object restyle(Object definition) {
        ItemLabel label = com.itemsmith.compat.legendarytooltips.LegendaryTooltipsBridge.current();
        if (definition == null || label == null) return null;

        if (com.itemsmith.compat.TooltipHosts.hostFor(label)
                != com.itemsmith.compat.TooltipHost.SIMPLY_TOOLTIPS) {
            return null;
        }

        Class<?> type = Reflect.type(DEFINITION);
        if (type == null || !type.isInstance(definition)) return null;

        Object colours = theme(label);
        if (colours == null) return null;

        Object[] parts = new Object[COMPONENTS.length];
        for (int i = 0; i < COMPONENTS.length; i++) {
            parts[i] = Reflect.call(Reflect.method(DEFINITION, COMPONENTS[i]), definition);
        }

        parts[0] = colours;

        String border = borderName(label);
        if (border != null) parts[2] = border;

        for (Constructor<?> candidate : type.getConstructors()) {
            if (candidate.getParameterCount() != COMPONENTS.length) continue;

            try {
                return candidate.newInstance(parts);
            } catch (Throwable e) {
                return null;
            }
        }
        return null;
    }

    /**
     * The border this item asks for, as a key Simply Tooltips will recognise, or null.
     *
     * <p>Their borders are named by constants in one class and referred to elsewhere by
     * lower-case keys, so the name the editor shows is folded down to match. A name they have
     * never heard of returns null, which leaves their own choice standing rather than a border
     * that does not exist.</p>
     */
    private static String borderName(ItemLabel label) {
        String asked = SimplyTooltipsTheme.borderStyle(label);
        if (asked == null || asked.isBlank()) return null;

        if (Reflect.staticField(BORDERS, asked) == null) return null;
        return asked.toLowerCase(java.util.Locale.ROOT);
    }

    /** The nineteen colours plus the shadow flag, in their record's order. */
    private static Object theme(ItemLabel label) {
        Class<?> type = Reflect.type(THEME);
        if (type == null) return null;

        int[] colours = SimplyTooltipsTheme.colours(label);

        for (Constructor<?> candidate : type.getConstructors()) {
            int count = candidate.getParameterCount();
            if (count != colours.length && count != colours.length + 1) continue;

            Object[] arguments = new Object[count];
            for (int i = 0; i < colours.length; i++) arguments[i] = colours[i];
            if (count > colours.length) arguments[colours.length] = SimplyTooltipsTheme.textShadow();

            try {
                return candidate.newInstance(arguments);
            } catch (Throwable ignored) {
                // Try the other arity before giving up on the whole theme.
            }
        }
        return null;
    }

    /** The border keys the editor should offer, which are their constants' names. */
    public static List<String> borderNames() {
        return SimplyTooltipsBridge.availableStyles();
    }
}
