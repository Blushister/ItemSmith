package com.itemsmith.compat.apotheosis;

import com.itemsmith.compat.Reflect;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What Apotheosis makes of an item, said plainly.
 *
 * <p>Written after two rounds of guessing why an item carrying a correct rarity, eight sockets
 * and three affixes showed nothing in game. The components were provably right -- the audit
 * log had them -- so the question was never whether Itemsmith wrote them but whether
 * Apotheosis would honour them, and that is a question only Apotheosis can answer.</p>
 *
 * <p>So it is asked directly, one line per thing that could be wrong, and the answers are put
 * in front of whoever is holding the item. A diagnostic that has to be read out of a log by
 * somebody who already knows what to look for is not a diagnostic.</p>
 */
public final class ApotheosisReport {

    private ApotheosisReport() {}

    private static final String LOOT_CATEGORY = "dev.shadowsoffire.apotheosis.loot.LootCategory";
    private static final String AFFIX = "dev.shadowsoffire.apotheosis.affix.Affix";
    private static final String AFFIX_HELPER = "dev.shadowsoffire.apotheosis.affix.AffixHelper";
    private static final String RARITY_REGISTRY = "dev.shadowsoffire.apotheosis.loot.RarityRegistry";
    private static final String DYNAMIC_REGISTRY = "dev.shadowsoffire.placebo.reload.DynamicRegistry";

    /**
     * Every line of the report, in the order they answer "why is nothing showing".
     *
     * @return plain text, one line each, never null and never empty
     */
    public static List<String> of(ItemStack stack) {
        List<String> lines = new ArrayList<>();

        if (!ApotheosisCompat.available()) {
            lines.add("Apotheosis: not installed, or its item components have moved.");
            return lines;
        }
        if (stack == null || stack.isEmpty()) {
            lines.add("Hold the item you want checked.");
            return lines;
        }

        lines.add("Apotheosis: installed, " + ApotheosisCompat.rarityIds().size()
                + " rarities and " + ApotheosisCompat.affixIds().size() + " affixes loaded.");

        ApotheosisGear gear = ApotheosisCompat.read(stack);
        lines.add("On the item: rarity " + (gear.rarity().isEmpty() ? "(none)" : gear.rarity())
                + ", sockets " + (gear.setsSockets() ? gear.sockets() : "(none)")
                + ", affixes " + gear.affixes().size() + ".");

        String category = categoryOf(stack);
        lines.add("Apotheosis calls this item's category: " + category + ".");

        // The two conditions that silently produce an item Apotheosis ignores entirely.
        if (gear.rarity().isEmpty()) {
            lines.add("No rarity: Apotheosis will not read the affixes at all.");
        }
        if ("none".equalsIgnoreCase(category)) {
            lines.add("Category none: Apotheosis treats this item as not equipment, "
                    + "so no affix can apply to it.");
        }

        lines.addAll(affixVerdicts(stack, gear));

        Object bound = Reflect.callStatic(
                Reflect.method(AFFIX_HELPER, "hasAffixes", ItemStack.class), stack);
        lines.add("Apotheosis' own answer to \"does this have affixes\": "
                + (bound == null ? "could not be asked" : bound) + ".");

        return lines;
    }

    /** One line per affix: whether Apotheosis would honour it on this item. */
    private static List<String> affixVerdicts(ItemStack stack, ApotheosisGear gear) {
        List<String> lines = new ArrayList<>();
        if (gear.affixes().isEmpty()) return lines;

        Object rarity = rarityValue(gear.rarity());
        Object category = Reflect.callStatic(
                Reflect.method(LOOT_CATEGORY, "forItem", ItemStack.class), stack);

        Class<?> categoryType = Reflect.type(LOOT_CATEGORY);
        Class<?> rarityType = Reflect.type(LOOT_RARITY_TYPE);
        Method canApply = categoryType == null || rarityType == null ? null
                : Reflect.method(AFFIX, "canApplyTo", ItemStack.class, categoryType, rarityType);

        for (Map.Entry<String, Float> entry : gear.affixes().entrySet()) {
            String verdict;
            if (canApply == null || rarity == null || category == null) {
                verdict = "could not be asked";
            } else {
                Object affix = affixValue(entry.getKey());
                Object answer = affix == null ? null
                        : Reflect.call(canApply, affix, stack, category, rarity);
                verdict = Boolean.TRUE.equals(answer) ? "applies" : "IGNORED by Apotheosis";
            }
            lines.add("  " + entry.getKey() + " at " + entry.getValue() + ": " + verdict);
        }
        return lines;
    }

    private static final String LOOT_RARITY_TYPE = "dev.shadowsoffire.apotheosis.loot.LootRarity";

    private static String categoryOf(ItemStack stack) {
        Object category = Reflect.callStatic(
                Reflect.method(LOOT_CATEGORY, "forItem", ItemStack.class), stack);
        if (category == null) return "unknown";

        Object key = Reflect.call(Reflect.method(LOOT_CATEGORY, "getKey"), category);
        return key == null ? category.toString() : key.toString();
    }

    private static Object rarityValue(String id) {
        if (id == null || id.isEmpty()) return null;

        net.minecraft.resources.ResourceLocation key =
                net.minecraft.resources.ResourceLocation.tryParse(id);
        if (key == null) return null;

        return Reflect.call(
                Reflect.method(DYNAMIC_REGISTRY, "getValue",
                        net.minecraft.resources.ResourceLocation.class),
                Reflect.staticField(RARITY_REGISTRY, "INSTANCE"), key);
    }

    private static Object affixValue(String id) {
        net.minecraft.resources.ResourceLocation key =
                net.minecraft.resources.ResourceLocation.tryParse(id);
        if (key == null) return null;

        return Reflect.call(
                Reflect.method(DYNAMIC_REGISTRY, "getValue",
                        net.minecraft.resources.ResourceLocation.class),
                Reflect.staticField("dev.shadowsoffire.apotheosis.affix.AffixRegistry", "INSTANCE"),
                key);
    }
}
