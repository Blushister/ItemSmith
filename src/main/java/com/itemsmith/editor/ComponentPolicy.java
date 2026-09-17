package com.itemsmith.editor;

import com.itemsmith.permission.PermissionNodes;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Maps each data component to the permission node that governs it.
 *
 * <p>A component with no entry here falls back to {@link PermissionNodes#NBT}, the widest
 * privilege. That default is deliberate: an unknown component -- one added by a future
 * Minecraft version or another mod -- must be treated as dangerous, never as harmless.</p>
 */
public final class ComponentPolicy {

    private ComponentPolicy() {}

    private static final Map<DataComponentType<?>, String> NODES = new HashMap<>();

    static {
        // Cosmetic: changes what the item looks like, never what it does.
        appearance(DataComponents.CUSTOM_NAME);
        appearance(DataComponents.ITEM_NAME);
        appearance(DataComponents.LORE);
        appearance(DataComponents.RARITY);
        appearance(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        appearance(DataComponents.CUSTOM_MODEL_DATA);
        appearance(DataComponents.DYED_COLOR);
        appearance(DataComponents.HIDE_ADDITIONAL_TOOLTIP);
        appearance(DataComponents.HIDE_TOOLTIP);

        // Gameplay numbers.
        stats(DataComponents.ATTRIBUTE_MODIFIERS);
        stats(DataComponents.ENCHANTMENTS);
        stats(DataComponents.STORED_ENCHANTMENTS);
        stats(DataComponents.MAX_DAMAGE);
        stats(DataComponents.DAMAGE);
        stats(DataComponents.UNBREAKABLE);
        stats(DataComponents.REPAIR_COST);
        stats(DataComponents.MAX_STACK_SIZE);

        // Remaining vanilla behaviour components.
        components(DataComponents.FOOD);
        components(DataComponents.TOOL);
        components(DataComponents.TRIM);
        components(DataComponents.POTION_CONTENTS);
        components(DataComponents.CAN_BREAK);
        components(DataComponents.CAN_PLACE_ON);
        components(DataComponents.FIRE_RESISTANT);
        components(DataComponents.INTANGIBLE_PROJECTILE);

        // Raw NBT is its own privilege level.
        NODES.put(DataComponents.CUSTOM_DATA, PermissionNodes.NBT);
    }

    private static void appearance(DataComponentType<?> type) {
        NODES.put(type, PermissionNodes.APPEARANCE);
    }

    private static void stats(DataComponentType<?> type) {
        NODES.put(type, PermissionNodes.STATS);
    }

    private static void components(DataComponentType<?> type) {
        NODES.put(type, PermissionNodes.COMPONENTS);
    }

    /** The node a player must hold to change {@code type}. Never null. */
    public static String nodeFor(DataComponentType<?> type) {
        return NODES.getOrDefault(type, PermissionNodes.NBT);
    }

    /** Registry id of a component, for error messages and audit lines. */
    public static String idOf(DataComponentType<?> type) {
        ResourceLocation id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
        return id == null ? type.toString() : id.toString();
    }
}
