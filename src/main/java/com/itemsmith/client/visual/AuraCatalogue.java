package com.itemsmith.client.visual;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The particles the editor offers, and what can be done with them.
 *
 * <p>A shortlist rather than the whole registry. Most particle types need arguments a name
 * alone cannot supply, or look like nothing at the size an aura draws them; listing all of
 * them would bury the two dozen that actually read well behind hundreds that do not. The
 * field beside the list still accepts any id, so nothing here is a ceiling.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class AuraCatalogue {

    private AuraCatalogue() {}

    /**
     * The particles a colour can actually be applied to.
     *
     * <p>An end rod is the colour an end rod is. Offering a tint that silently does nothing
     * would be worse than not offering one, so the editor greys the swatch out elsewhere.</p>
     */
    private static final List<String> COLOURABLE_VANILLA =
            List.of("minecraft:dust", "minecraft:entity_effect");

    /**
     * Ours first, then vanilla.
     *
     * <p>Not vanity: every particle above the line takes a colour and every one below it
     * mostly does not, so this ordering is also the answer to "why is the tint greyed out".</p>
     */
    public static final List<String> SUGGESTED = concat(
            com.itemsmith.visual.ItemsmithParticles.IDS,
            List.of(
            "minecraft:end_rod",
            "minecraft:dust",
            "minecraft:entity_effect",
            "minecraft:flame",
            "minecraft:soul_fire_flame",
            "minecraft:snowflake",
            "minecraft:electric_spark",
            "minecraft:enchant",
            "minecraft:happy_villager",
            "minecraft:heart",
            "minecraft:crit",
            "minecraft:enchanted_hit",
            "minecraft:portal",
            "minecraft:reverse_portal",
            "minecraft:dragon_breath",
            "minecraft:sculk_soul",
            "minecraft:glow",
            "minecraft:wax_on",
            "minecraft:cherry_leaves",
            "minecraft:smoke",
            "minecraft:cloud",
            "minecraft:squid_ink",
            "minecraft:totem_of_undying",
            "minecraft:firework"));

    private static List<String> concat(List<String> first, List<String> second) {
        List<String> all = new ArrayList<>(first);
        all.addAll(second);
        return List.copyOf(all);
    }

    /** Whether a tint would do anything. Every particle of ours does. */
    public static boolean colourable(String particle) {
        return particle.startsWith("itemsmith:") || COLOURABLE_VANILLA.contains(particle);
    }

    /** The shortlist filtered by what has been typed so far, newest match first. */
    public static List<String> search(String filter, int limit) {
        String needle = filter == null ? "" : filter.toLowerCase(Locale.ROOT).trim();
        List<String> found = new ArrayList<>();

        for (String id : SUGGESTED) {
            if (found.size() >= limit) break;
            if (needle.isEmpty() || id.contains(needle)) found.add(id);
        }
        return found;
    }
}
