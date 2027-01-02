package com.itemsmith.editor;

import com.itemsmith.permission.PermissionNodes;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * The security core of Itemsmith.
 *
 * <p>The client sends back a whole {@link ItemStack} rather than a list of typed edit
 * operations. That is what will make a raw-NBT tab possible without inventing an edit
 * language -- but it means this class carries the entire trust boundary alone. Every rule
 * below is the only thing standing between a permission node and an arbitrary item.</p>
 */
public final class EditValidator {

    private EditValidator() {}

    public static final String KEY_EMPTY = "itemsmith.reject.empty";
    public static final String KEY_ITEM_CHANGED = "itemsmith.reject.item_changed";
    public static final String KEY_COUNT = "itemsmith.reject.count";
    public static final String KEY_NO_PERMISSION = "itemsmith.reject.component_denied";
    public static final String KEY_ATTRIBUTE_CAP = "itemsmith.reject.attribute_cap";
    public static final String KEY_ENCHANT_CAP = "itemsmith.reject.enchant_cap";
    public static final String KEY_DURABILITY_CAP = "itemsmith.reject.durability_cap";
    public static final String KEY_SLOT_CHANGED = "itemsmith.reject.slot_changed";
    public static final String KEY_SESSION_EXPIRED = "itemsmith.reject.session_expired";
    public static final String KEY_APOTHEOSIS = "itemsmith.reject.apotheosis";

    public static final String KEY_UNSAVEABLE = "itemsmith.reject.unsaveable";

    /**
     * Refuses what the game could hold but not write: the network takes a stack size of 500,
     * then every save of the player carrying it fails.
     */
    public static ValidationResult validateSaveable(ItemStack edited,
                                                    net.minecraft.core.HolderLookup.Provider registries) {
        return ItemStack.CODEC.encodeStart(
                        registries.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), edited)
                .error()
                .map(error -> ValidationResult.rejected(KEY_UNSAVEABLE, error.message()))
                .orElseGet(ValidationResult::accepted);
    }

    /** Numeric ceilings, read from config and passed in so this class stays testable. */
    public record Limits(double maxAttributeAmount, int maxEnchantmentLevel, int maxDurability) {}

    /**
     * Confirms the slot still holds what the session pinned.
     *
     * <p>Called before {@link #validate} and separately from it: this is a check about the
     * world, not about the submitted stack.</p>
     */
    public static ValidationResult validateSlotUnchanged(ItemStack liveSlotStack, EditSession session) {
        // An item that works while held writes its own cooldown with the editor open.
        if (!ItemStack.matches(withoutRuntime(liveSlotStack), withoutRuntime(session.original()))) {
            return ValidationResult.rejected(KEY_SLOT_CHANGED);
        }
        return ValidationResult.accepted();
    }

    /**
     * Validates a submitted stack against the session it belongs to.
     *
     * @param edited       stack as the client sent it
     * @param session      session pinned at open time
     * @param grantedNodes nodes the player holds <em>now</em> -- never the ones the client claims
     */
    public static ValidationResult validate(ItemStack edited,
                                            EditSession session,
                                            Set<String> grantedNodes,
                                            Limits limits) {
        ItemStack original = session.original();

        if (edited.isEmpty()) {
            return ValidationResult.rejected(KEY_EMPTY);
        }

        // The editor changes an item, it never substitutes one. Allowing the base item to
        // change would turn "edit this stick" into "give me a netherite sword".
        if (!ItemStack.isSameItem(edited, original)) {
            return ValidationResult.rejected(KEY_ITEM_CHANGED);
        }

        if (edited.getCount() != original.getCount()) {
            return ValidationResult.rejected(KEY_COUNT, String.valueOf(edited.getCount()));
        }

        for (DataComponentType<?> type : changedComponents(original, edited)) {
            Set<String> required = type == DataComponents.CUSTOM_DATA
                    ? customDataNodes(original, edited)
                    : Set.of(ComponentPolicy.nodeFor(type));

            for (String node : required) {
                if (!grantedNodes.contains(node)) {
                    return ValidationResult.rejected(KEY_NO_PERMISSION, ComponentPolicy.idOf(type));
                }
            }
        }

        return validateCaps(edited, limits);
    }

    /**
     * Which nodes govern a {@code custom_data} change.
     *
     * <p>Abilities, item rules and the aura all live inside {@code custom_data}, so a naive
     * rule would demand the raw NBT privilege to toggle an explosion -- handing an event host
     * the keys to every tag on the item. Each managed group is compared on its own, and only
     * the groups that actually moved are charged for: making a reward sparkle asks for the
     * visuals node and nothing else.</p>
     *
     * <p>The set can be empty, which is the answer when {@code custom_data} was reported as
     * changed but every difference sits in the runtime keys a player never edits.</p>
     */
    static Set<String> customDataNodes(ItemStack original, ItemStack edited) {
        Set<String> nodes = new HashSet<>();

        // Anything outside what Itemsmith manages is arbitrary NBT, whatever else moved.
        if (!withoutManagedKeys(original).equals(withoutManagedKeys(edited))) {
            nodes.add(PermissionNodes.NBT);
        }
        if (differs(original, edited, ABILITY_KEYS)) nodes.add(PermissionNodes.ABILITIES);
        if (differs(original, edited, VISUAL_KEYS)) nodes.add(PermissionNodes.VISUALS);
        if (differs(original, edited, APPEARANCE_KEYS)) nodes.add(PermissionNodes.APPEARANCE);

        return nodes;
    }

    /** Keys Itemsmith owns, including the runtime ones a player never edits directly. */
    private static final String[] MANAGED_KEYS =
            {"abilities", "rules", "aura", "label", "skin", "cooldowns", "counter"};

    /** What a worn ability writes on the item by itself, at any moment. */
    private static final String[] RUNTIME_KEYS = {"cooldowns", "counter"};

    /** The curated gameplay structures, gated by {@link PermissionNodes#ABILITIES}. */
    private static final String[] ABILITY_KEYS = {"abilities", "rules"};

    /** The purely cosmetic ones, gated by {@link PermissionNodes#VISUALS}. */
    private static final String[] VISUAL_KEYS = {"aura", "label"};

    /**
     * The skin, gated by {@link PermissionNodes#APPEARANCE} like the name and the model data
     * it stands in for. It lives in custom_data for the renderer's convenience, but it is the
     * same kind of decision as a rename, and whoever may rename may reshape.
     */
    private static final String[] APPEARANCE_KEYS = {"skin"};

    /** Whether any of the named keys differs between the two stacks. */
    private static boolean differs(ItemStack original, ItemStack edited, String[] keys) {
        CompoundTag before = itemsmithRoot(original);
        CompoundTag after = itemsmithRoot(edited);

        for (String key : keys) {
            Tag left = before.get(key);
            Tag right = after.get(key);
            if (!Objects.equals(left, right)) return true;
        }
        return false;
    }

    private static CompoundTag itemsmithRoot(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return new CompoundTag();

        CompoundTag tag = data.copyTag();
        return tag.contains(ItemStamp.ROOT) ? tag.getCompound(ItemStamp.ROOT) : new CompoundTag();
    }

    private static CompoundTag withoutManagedKeys(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return new CompoundTag();

        CompoundTag tag = data.copyTag();
        if (!tag.contains(ItemStamp.ROOT)) return tag;

        CompoundTag itemsmith = tag.getCompound(ItemStamp.ROOT);
        for (String key : MANAGED_KEYS) itemsmith.remove(key);

        if (itemsmith.isEmpty()) {
            tag.remove(ItemStamp.ROOT);
        } else {
            tag.put(ItemStamp.ROOT, itemsmith);
        }
        return tag;
    }

    private static ItemStack withoutRuntime(ItemStack stack) {
        if (!stack.has(DataComponents.CUSTOM_DATA)) return stack;

        ItemStack copy = stack.copy();
        CustomData.update(DataComponents.CUSTOM_DATA, copy, tag -> {
            if (!tag.contains(ItemStamp.ROOT)) return;
            CompoundTag root = tag.getCompound(ItemStamp.ROOT);
            for (String key : RUNTIME_KEYS) root.remove(key);
            if (root.isEmpty()) tag.remove(ItemStamp.ROOT);
        });
        return copy;
    }

    /** Components whose value differs between the two stacks, in either direction. */
    static Set<DataComponentType<?>> changedComponents(ItemStack original, ItemStack edited) {
        Set<DataComponentType<?>> types = new HashSet<>();
        for (TypedDataComponent<?> component : original.getComponents()) {
            types.add(component.type());
        }
        for (TypedDataComponent<?> component : edited.getComponents()) {
            types.add(component.type());
        }

        Set<DataComponentType<?>> changed = new HashSet<>();
        for (DataComponentType<?> type : types) {
            if (!Objects.equals(original.get(type), edited.get(type))) {
                changed.add(type);
            }
        }
        return changed;
    }

    private static ValidationResult validateCaps(ItemStack edited, Limits limits) {
        ItemAttributeModifiers modifiers = edited.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (modifiers != null) {
            for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
                double amount = Math.abs(entry.modifier().amount());
                // Written this way round so that NaN is refused too.
                if (!(amount <= limits.maxAttributeAmount())) {
                    return ValidationResult.rejected(KEY_ATTRIBUTE_CAP, String.valueOf(amount));
                }
            }
        }

        ValidationResult enchantments = validateEnchantments(
                edited.get(DataComponents.ENCHANTMENTS), limits);
        if (!enchantments.ok()) return enchantments;

        ValidationResult stored = validateEnchantments(
                edited.get(DataComponents.STORED_ENCHANTMENTS), limits);
        if (!stored.ok()) return stored;

        // Apotheosis carries its own ceilings, and they are not vanilla's: an affix is an
        // attribute modifier the attribute cap above never sees, because it is computed from a
        // level rather than written on the item.
        String apotheosis = com.itemsmith.compat.apotheosis.ApotheosisCompat.read(edited).problem();
        if (apotheosis != null) {
            return ValidationResult.rejected(KEY_APOTHEOSIS, apotheosis);
        }

        Integer maxDamage = edited.get(DataComponents.MAX_DAMAGE);
        if (maxDamage != null && maxDamage > limits.maxDurability()) {
            return ValidationResult.rejected(KEY_DURABILITY_CAP, String.valueOf(maxDamage));
        }

        return ValidationResult.accepted();
    }

    private static ValidationResult validateEnchantments(ItemEnchantments enchantments, Limits limits) {
        if (enchantments == null) return ValidationResult.accepted();

        for (Holder<Enchantment> enchantment : enchantments.keySet()) {
            int level = enchantments.getLevel(enchantment);
            if (level > limits.maxEnchantmentLevel()) {
                return ValidationResult.rejected(KEY_ENCHANT_CAP, String.valueOf(level));
            }
        }
        return ValidationResult.accepted();
    }
}
