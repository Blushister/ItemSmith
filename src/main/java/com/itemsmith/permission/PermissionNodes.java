package com.itemsmith.permission;

/**
 * Permission nodes recognised by Itemsmith.
 *
 * <p>{@link #EDIT} opens the editor. The remaining nodes gate <em>groups of data
 * components</em>: a staff member may be allowed to recolour a name without being allowed
 * to change attack damage. See {@code com.itemsmith.editor.ComponentPolicy}.</p>
 */
public final class PermissionNodes {

    private PermissionNodes() {}

    /** Required to open the editor at all. */
    public static final String EDIT = "itemsmith.edit";

    /** Cosmetic components: name, lore, rarity, glint, model data, dye. */
    public static final String APPEARANCE = "itemsmith.appearance";

    /** Gameplay-affecting components: attributes, enchantments, durability. */
    public static final String STATS = "itemsmith.stats";

    /** Remaining vanilla components: food, tool, trim, potion contents, block predicates. */
    public static final String COMPONENTS = "itemsmith.components";

    /**
     * Building abilities and setting the standing item rules.
     *
     * <p>Both live inside {@code custom_data}, but they are a curated, bounded structure --
     * quite unlike arbitrary NBT. An event host granted this can compose an explosion without
     * being handed the keys to every tag on the item.</p>
     */
    public static final String ABILITIES = "itemsmith.abilities";

    /**
     * The permanent look of an item: its aura.
     *
     * <p>Separate from {@link #ABILITIES} because the two are wanted by different people. An
     * event host who should be able to make a reward sparkle has no business composing an
     * explosion, and a server that grants one should not be forced to grant the other.</p>
     */
    public static final String VISUALS = "itemsmith.visuals";

    /**
     * The library: saving finished items, deleting them, and handing them out.
     *
     * <p>Separate from {@link #EDIT} because it is a different job. Someone running an event
     * needs to distribute prepared rewards without being able to author new ones, and someone
     * building rewards does not automatically need to be able to put items in other people's
     * inventories.</p>
     */
    public static final String LIBRARY = "itemsmith.library";

    /**
     * Apotheosis' own rarity, sockets and affixes.
     *
     * <p>Its own node because it is its own kind of power. An affix is a real attribute
     * modifier and a rarity is a real loot band: a server running Apotheosis has balanced
     * around what those numbers mean, and an event host who may make an item sparkle should
     * not thereby be able to stamp a legendary on it.</p>
     */
    public static final String APOTHEOSIS = "itemsmith.apotheosis";

    /** Raw {@code custom_data} editing -- the widest privilege. */
    public static final String NBT = "itemsmith.nbt";
}
