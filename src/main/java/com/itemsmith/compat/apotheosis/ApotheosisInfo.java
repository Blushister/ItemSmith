package com.itemsmith.compat.apotheosis;

import com.itemsmith.compat.Reflect;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.util.AttributeTooltipContext;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What a gem or an affix actually does, in Apotheosis' own words.
 *
 * <p>A name says nothing about either. A pack ships dozens of gems, and "Ballast" and
 * "Citrine" are two labels rather than two choices; an affix called "Piercing" could be one
 * point of armour ignored or twenty. What tells you which one you want is the number, and
 * Apotheosis already writes those out for its own tooltips. So none of it is reconstructed
 * here -- it is read back off the mod that will apply it, which is also the only way for the
 * editor to be right when a datapack has retuned something.</p>
 *
 * <p>Client-only, and separate from {@link ApotheosisCompat} for that reason: that class is
 * asked questions by the validator on a dedicated server, where none of this exists.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ApotheosisInfo {

    private ApotheosisInfo() {}

    private static final String AFFIX_INSTANCE = "dev.shadowsoffire.apotheosis.affix.AffixInstance";
    private static final String AFFIX_REGISTRY = "dev.shadowsoffire.apotheosis.affix.AffixRegistry";
    private static final String RARITY_REGISTRY = "dev.shadowsoffire.apotheosis.loot.RarityRegistry";
    private static final String DYNAMIC_REGISTRY = "dev.shadowsoffire.placebo.reload.DynamicRegistry";

    /**
     * Cached, because the editor asks while laying out a list of a dozen and the answer cannot
     * change without a datapack reload, which clears this along with everything else.
     */
    private static final Map<String, List<String>> LINES = new ConcurrentHashMap<>();

    /** Far more than either needs; a runaway tooltip would cover the editor it explains. */
    private static final int MAX_LINES = 12;

    // -- gems ------------------------------------------------------------------

    /**
     * What this gem does, at this purity.
     *
     * <p>Taken from the gem item's own tooltip rather than from its bonus list, because that
     * tooltip is what a player will read and it already breaks the bonuses down by the kind of
     * item they land on. Its first line is the gem's name, which the row being hovered already
     * shows, so it is dropped.</p>
     */
    public static List<String> gem(String gemId, String purity) {
        if (gemId == null || gemId.isEmpty()) return List.of();

        return LINES.computeIfAbsent("gem:" + gemId + '@' + purity, key -> readGem(gemId, purity));
    }

    private static List<String> readGem(String gemId, String purity) {
        ItemStack gem = ApotheosisCompat.gemStack(gemId, purity);
        if (gem == null || gem.isEmpty()) return List.of(gemId);

        List<Component> lines;
        try {
            lines = gem.getTooltipLines(Item.TooltipContext.EMPTY,
                    Minecraft.getInstance().player, TooltipFlag.NORMAL);
        } catch (Throwable e) {
            // Another mod's tooltip listener, thrown off by being asked outside a real
            // tooltip. Worth surviving: the editor still has a gem to offer.
            return List.of(gemId);
        }

        List<String> plain = new ArrayList<>();
        for (int i = 1; i < lines.size() && plain.size() < MAX_LINES; i++) {
            String text = lines.get(i).getString();
            if (!text.isBlank()) plain.add(text);
        }

        plain.add(gemId);
        return List.copyOf(plain);
    }

    // -- affixes ---------------------------------------------------------------

    /**
     * What this affix does to this item, at this level and band.
     *
     * <p>All four matter. Apotheosis works an affix's numbers out from the item's loot
     * category, the rarity band and the level together, so the same affix at the same level
     * reads differently on a sword and on a helmet -- and a description that ignored that
     * would be worse than none, because it would look authoritative.</p>
     */
    public static List<String> affix(String affixId, float level, String rarityId,
                                     ItemStack target) {
        if (affixId == null || affixId.isEmpty()) return List.of();

        String key = "affix:" + affixId + '@' + level + '@' + rarityId + '@'
                + (target == null ? "" : target.getItem());
        return LINES.computeIfAbsent(key, ignored -> readAffix(affixId, level, rarityId, target));
    }

    private static List<String> readAffix(String affixId, float level, String rarityId,
                                          ItemStack target) {
        Object instance = affixInstance(affixId, level, rarityId, target);
        if (instance == null) return List.of(affixId);

        List<String> plain = new ArrayList<>();
        add(plain, Reflect.call(Reflect.method(AFFIX_INSTANCE, "getDescription",
                AttributeTooltipContext.class), instance, context()));
        add(plain, Reflect.call(Reflect.method(AFFIX_INSTANCE, "getAugmentingText",
                AttributeTooltipContext.class), instance, context()));

        if (plain.isEmpty()) return List.of(affixId);

        plain.add(affixId);
        return List.copyOf(plain);
    }

    private static void add(List<String> lines, Object component) {
        if (!(component instanceof Component text)) return;

        String plain = text.getString();
        if (!plain.isBlank() && lines.size() < MAX_LINES) lines.add(plain);
    }

    /**
     * One affix, bound to the item it is being considered for.
     *
     * <p>Built rather than read off the item, so that the picker can explain an affix that is
     * not on the item yet. That is the moment the explanation is worth most: it is what the
     * choice is being made on.</p>
     */
    private static Object affixInstance(String affixId, float level, String rarityId,
                                        ItemStack target) {
        Object affix = holder(AFFIX_REGISTRY, affixId);
        Object rarity = holder(RARITY_REGISTRY, rarityId);
        if (affix == null || rarity == null || target == null) return null;

        Class<?> type = Reflect.type(AFFIX_INSTANCE);
        if (type == null) return null;

        for (Constructor<?> candidate : type.getConstructors()) {
            if (candidate.getParameterCount() != 4) continue;

            try {
                return candidate.newInstance(affix, level, rarity, target);
            } catch (Throwable e) {
                return null;
            }
        }
        return null;
    }

    /** A handle on one entry of an Apotheosis reload registry, bound or not. */
    private static Object holder(String registryClass, String id) {
        if (id == null || id.isEmpty()) return null;

        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null) return null;

        Method holder = Reflect.method(DYNAMIC_REGISTRY, "holder", ResourceLocation.class);
        return Reflect.call(holder, Reflect.staticField(registryClass, "INSTANCE"), key);
    }

    /** The context Apotheosis wants for a description: who is asking, and how much detail. */
    private static AttributeTooltipContext context() {
        return AttributeTooltipContext.of(Minecraft.getInstance().player,
                Item.TooltipContext.EMPTY, TooltipFlag.NORMAL);
    }

    /** Forgets every description, for a datapack reload. */
    public static void forget() {
        LINES.clear();
    }
}
