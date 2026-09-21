package com.itemsmith.mixin;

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

            "com.itemsmith.mixin.SimplyThemeMixin",
            "net.sweenus.simplytooltips.client.render.TooltipRenderer");

    @Override
    public void onLoad(String mixinPackage) {}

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

        try {
            Class.forName(guard, false, ItemsmithMixinPlugin.class.getClassLoader());
            return true;
        } catch (Throwable e) {
            return false;
        }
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
