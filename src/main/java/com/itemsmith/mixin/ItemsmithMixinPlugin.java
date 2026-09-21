package com.itemsmith.mixin;

import com.itemsmith.Itemsmith;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keeps an Itemsmith mixin from being applied where there is nothing to apply it to.
 *
 * <p>Mixin is asked, before anything is transformed, whether each mixin should run. Answering
 * honestly here is what lets Itemsmith ship mixins against mods it does not depend on: on a
 * pack without one of them, that mixin is skipped outright rather than failing to find its
 * target and filling the log with something that looks like a crash.</p>
 *
 * <p>The check is on the class rather than on the mod list, because this runs long before the
 * mod list exists.</p>
 */
public final class ItemsmithMixinPlugin implements IMixinConfigPlugin {

    /** The mixin class to the class whose presence makes it worth applying. */
    private static final Map<String, String> GUARDS = Map.of(
            "com.itemsmith.mixin.LegendaryFrameMixin",
            "com.anthonyhilyard.legendarytooltips.config.LegendaryTooltipsConfig",

            "com.itemsmith.mixin.LegendaryBorderMixin",
            "com.anthonyhilyard.legendarytooltips.tooltip.TooltipDecor",

            "com.itemsmith.mixin.LegendaryColourMixin",
            "com.anthonyhilyard.legendarytooltips.LegendaryTooltips",

            "com.itemsmith.mixin.SimplyThemeMixin",
            "net.sweenus.simplytooltips.client.render.TooltipRenderer");

    @Override
    public void onLoad(String mixinPackage) {
        // Said out loud, because the alternative is what happened twice: a mixin that never
        // applied looks exactly like a mixin that applied and did nothing, and there is no
        // way to tell the two apart from in front of a tooltip.
        Itemsmith.LOGGER.info("[Itemsmith] Mixin config loaded for {}.", mixinPackage);
    }

    @Override
    public String getRefMapperConfig() {
        // None needed: the only target is another mod's class, and mod classes are never
        // remapped. Nothing here touches a vanilla name.
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String guard = GUARDS.get(mixinClassName);
        if (guard == null) return true;

        boolean present;
        try {
            Class.forName(guard, false, ItemsmithMixinPlugin.class.getClassLoader());
            present = true;
        } catch (Throwable e) {
            present = false;
        }

        Itemsmith.LOGGER.info("[Itemsmith] {} {}: {} is {}.",
                present ? "Applying" : "Skipping",
                mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1),
                guard, present ? "present" : "absent");
        return present;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass,
                         String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass,
                          String mixinClassName, IMixinInfo mixinInfo) {}
}
