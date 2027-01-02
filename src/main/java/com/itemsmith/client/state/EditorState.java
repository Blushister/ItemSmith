package com.itemsmith.client.state;

import com.itemsmith.client.color.GradientBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The editor's working copy.
 *
 * <p>Everything the screen shows derives from this object and {@link #toStack()} is the one
 * place it turns back into an {@link ItemStack}. Text is kept as plain strings plus colour
 * stops rather than as half-built components, which is what lets the preview, the colour
 * workshop and every field read the same truth.</p>
 */
public final class EditorState {

    private final UUID sessionId;
    private final ItemStack original;
    private final Set<String> grantedNodes;

    // -- appearance ----------------------------------------------------------

    private final Written writtenName;
    private String nameText;
    private final List<Integer> nameStops = new ArrayList<>();

    private final Written writtenItemName;
    private String itemNameText;
    private final List<Integer> itemNameStops = new ArrayList<>();

    private final List<LoreLine> lore = new ArrayList<>();

    private Rarity rarity;
    private Boolean glintOverride;
    private Integer customModelData;

    // -- stats ---------------------------------------------------------------

    private Integer maxDamage;
    private Integer damage;
    private boolean unbreakable;
    private Integer repairCost;
    private Integer maxStackSize;

    private final DataComponentType<ItemEnchantments> enchantmentsType;
    private final List<EnchantEntry> enchantments = new ArrayList<>();
    private final List<AttributeEntry> attributes = new ArrayList<>();

    // -- components ----------------------------------------------------------

    private Integer foodNutrition;
    private Float foodSaturation;
    private boolean foodAlwaysEat;
    private Holder<net.minecraft.world.item.alchemy.Potion> potion;
    private boolean fireResistant;
    private boolean hideAttributes;
    private boolean hideEnchantments;
    private boolean hideUnbreakable;
    private boolean hideAdditionalTooltip;
    private boolean hideTooltip;
    private Integer dyedColor;

    private final List<com.itemsmith.ability.Ability> abilities = new ArrayList<>();
    private com.itemsmith.visual.Aura aura;
    private com.itemsmith.visual.ItemLabel label;
    private com.itemsmith.visual.ItemSkin skin;
    /**
     * What Apotheosis says about the item, when Apotheosis is installed.
     *
     * <p>Read from the stack at open time and written back whole. It is never null, so every
     * tab can ask without checking; on a server without Apotheosis it is simply empty and
     * writing it back does nothing.</p>
     */
    private com.itemsmith.compat.apotheosis.ApotheosisGear gear =
            com.itemsmith.compat.apotheosis.ApotheosisGear.NONE;

    private boolean soulbound;
    private int expireHours;
    private boolean ownerLock;

    // -- raw data ------------------------------------------------------------

    private String customDataSnbt;
    private String customDataError;

    /**
     * A text as it was on the item. Left alone it goes back untouched; once edited, bold,
     * italics and the rest of its first letters' style carry over to the new one.
     */
    private record Written(Component whole, String text, List<Integer> stops, Style style) {

        static Written of(@javax.annotation.Nullable Component whole) {
            if (whole == null) return new Written(null, "", List.of(), Style.EMPTY);

            Style first = whole.<Style>visit((style, text) ->
                    text.isEmpty() ? Optional.empty() : Optional.of(style), Style.EMPTY)
                    .orElse(Style.EMPTY);
            return new Written(whole, whole.getString(), extractStops(whole), first);
        }

        Component rewrite(String newText, List<Integer> newStops) {
            if (whole != null && newText.equals(text) && newStops.equals(stops)) return whole;
            return GradientBuilder.styled(colour(newText, newStops), style);
        }
    }

    /** One lore row: its text and the colour stops applied across it. */
    public static final class LoreLine {
        public String text;
        public final List<Integer> stops = new ArrayList<>();
        private Written written = Written.of(null);

        private LoreLine(Component line) {
            this(line.getString(), extractStops(line));
            this.written = Written.of(line);
        }

        public LoreLine(String text, List<Integer> stops) {
            this.text = text == null ? "" : text;
            if (stops != null) this.stops.addAll(stops);
        }
    }

    /** One enchantment and its level, kept in insertion order for a stable UI. */
    public static final class EnchantEntry {
        public final Holder<Enchantment> enchantment;
        public int level;

        public EnchantEntry(Holder<Enchantment> enchantment, int level) {
            this.enchantment = enchantment;
            this.level = level;
        }
    }

    /** One attribute modifier, flattened into the fields the editor exposes. */
    public static final class AttributeEntry {
        public net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute;
        public double amount;
        public net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation operation;
        public net.minecraft.world.entity.EquipmentSlotGroup slot;
        /** The id the modifier came with; null for one added here. */
        @javax.annotation.Nullable
        private net.minecraft.resources.ResourceLocation id;

        public AttributeEntry(
                net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                double amount,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation operation,
                net.minecraft.world.entity.EquipmentSlotGroup slot) {
            this.attribute = attribute;
            this.amount = amount;
            this.operation = operation;
            this.slot = slot;
        }
    }

    /** What an edit of nothing would build; made on first use. */
    private ItemStack untouched;

    public EditorState(UUID sessionId, ItemStack original, Set<String> grantedNodes) {
        this.sessionId = sessionId;
        this.original = original.copy();
        this.grantedNodes = Set.copyOf(grantedNodes);

        Component customName = original.get(DataComponents.CUSTOM_NAME);
        this.writtenName = Written.of(customName);
        this.nameText = customName == null ? "" : customName.getString();
        if (customName != null) nameStops.addAll(extractStops(customName));

        Component itemName = original.get(DataComponents.ITEM_NAME);
        this.writtenItemName = Written.of(itemName);
        this.itemNameText = itemName == null ? "" : itemName.getString();
        if (itemName != null) itemNameStops.addAll(extractStops(itemName));

        ItemLore existingLore = original.get(DataComponents.LORE);
        if (existingLore != null) {
            for (Component line : existingLore.lines()) {
                lore.add(new LoreLine(line));
            }
        }

        this.rarity = original.get(DataComponents.RARITY);
        this.glintOverride = original.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);

        CustomModelData modelData = original.get(DataComponents.CUSTOM_MODEL_DATA);
        this.customModelData = modelData == null ? null : modelData.value();

        this.maxDamage = original.get(DataComponents.MAX_DAMAGE);
        this.damage = original.get(DataComponents.DAMAGE);
        this.unbreakable = original.has(DataComponents.UNBREAKABLE);
        this.repairCost = original.get(DataComponents.REPAIR_COST);
        this.maxStackSize = original.get(DataComponents.MAX_STACK_SIZE);

        net.minecraft.world.item.component.Unbreakable sturdy =
                original.get(DataComponents.UNBREAKABLE);
        this.hideUnbreakable = sturdy != null && !sturdy.showInTooltip();

        // A book holds its enchantments for an anvil, in a component of their own.
        this.enchantmentsType = original.has(DataComponents.STORED_ENCHANTMENTS)
                ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
        ItemEnchantments existing = original.get(enchantmentsType);
        if (existing != null) {
            // The flag has no getter; asking for the shown version and comparing answers it.
            this.hideEnchantments = !existing.isEmpty() && !existing.withTooltip(true).equals(existing);
            for (Holder<Enchantment> holder : existing.keySet()) {
                enchantments.add(new EnchantEntry(holder, existing.getLevel(holder)));
            }
        }

        ItemAttributeModifiers modifiers = original.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (modifiers != null) {
            for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
                AttributeEntry kept = new AttributeEntry(entry.attribute(),
                        entry.modifier().amount(), entry.modifier().operation(), entry.slot());
                kept.id = entry.modifier().id();
                attributes.add(kept);
            }
            this.hideAttributes = !modifiers.showInTooltip();
        }
        // Armour keeps its values on the item type, not on the stack. Left unlisted, the
        // first attribute added here would replace them all.
        if (attributes.isEmpty()) attributes.addAll(defaults());

        net.minecraft.world.food.FoodProperties food = original.get(DataComponents.FOOD);
        if (food != null) {
            this.foodNutrition = food.nutrition();
            this.foodSaturation = food.saturation();
            this.foodAlwaysEat = food.canAlwaysEat();
        }

        net.minecraft.world.item.alchemy.PotionContents contents =
                original.get(DataComponents.POTION_CONTENTS);
        this.potion = contents == null ? null : contents.potion().orElse(null);

        this.fireResistant = original.has(DataComponents.FIRE_RESISTANT);
        this.hideAdditionalTooltip = original.has(DataComponents.HIDE_ADDITIONAL_TOOLTIP);
        this.hideTooltip = original.has(DataComponents.HIDE_TOOLTIP);

        net.minecraft.world.item.component.DyedItemColor dyed =
                original.get(DataComponents.DYED_COLOR);
        this.dyedColor = dyed == null ? null : dyed.rgb();

        // An item made by the previous flat effect system is converted on the way in, so
        // nothing built last week stops working.
        this.abilities.addAll(com.itemsmith.ability.LegacyEffects.needsMigration(original)
                ? com.itemsmith.ability.LegacyEffects.migrate(original)
                : com.itemsmith.ability.AbilityStorage.read(original));

        this.aura = com.itemsmith.visual.AuraStorage.read(original);
        this.label = com.itemsmith.visual.LabelStorage.read(original);
        this.skin = com.itemsmith.visual.SkinStorage.read(original);

        this.gear = com.itemsmith.compat.apotheosis.ApotheosisCompat.read(original);

        this.soulbound = com.itemsmith.rule.ItemRules.soulbound(original);
        this.expireHours = com.itemsmith.rule.ItemRules.expireHours(original);
        this.ownerLock = com.itemsmith.rule.ItemRules.ownerLock(original);

        net.minecraft.world.item.component.CustomData customData =
                original.get(DataComponents.CUSTOM_DATA);
        this.customDataSnbt = customData == null ? "{}" : customData.copyTag().toString();
    }

    /** What Apotheosis will be told about this item. Never null. */
    public com.itemsmith.compat.apotheosis.ApotheosisGear gear() {
        return gear;
    }

    public void gear(com.itemsmith.compat.apotheosis.ApotheosisGear value) {
        this.gear = value == null ? com.itemsmith.compat.apotheosis.ApotheosisGear.NONE : value;
    }

    // -- identity ------------------------------------------------------------

    public UUID sessionId() {
        return sessionId;
    }

    public ItemStack original() {
        return original;
    }

    public boolean may(String node) {
        return grantedNodes.contains(node);
    }

    // -- name ----------------------------------------------------------------

    public String nameText() {
        return nameText;
    }

    public void nameText(String text) {
        this.nameText = text;
    }

    public List<Integer> nameStops() {
        return nameStops;
    }

    public String itemNameText() {
        return itemNameText;
    }

    public void itemNameText(String text) {
        this.itemNameText = text;
    }

    public List<Integer> itemNameStops() {
        return itemNameStops;
    }

    /** The custom name exactly as it will look in game -- what the preview renders. */
    public Component nameComponent() {
        if (!nameText.isEmpty()) return writtenName.rewrite(nameText, nameStops);
        if (!itemNameText.isEmpty()) return writtenItemName.rewrite(itemNameText, itemNameStops);
        return original.getItem().getName(original);
    }

    // -- lore ----------------------------------------------------------------

    public List<LoreLine> lore() {
        return lore;
    }

    public void addLoreLine() {
        lore.add(new LoreLine("", List.of()));
    }

    public void removeLoreLine(int index) {
        if (index >= 0 && index < lore.size()) lore.remove(index);
    }

    /** Moves a row one step; an out-of-range move is ignored rather than clamped. */
    public void moveLoreLine(int index, int delta) {
        int target = index + delta;
        if (index < 0 || index >= lore.size() || target < 0 || target >= lore.size()) return;
        lore.add(target, lore.remove(index));
    }

    public List<Component> loreComponents() {
        List<Component> components = new ArrayList<>(lore.size());
        for (LoreLine line : lore) components.add(line.written.rewrite(line.text, line.stops));
        return components;
    }

    // -- display -------------------------------------------------------------

    public Rarity rarity() {
        return rarity;
    }

    public void rarity(Rarity rarity) {
        this.rarity = rarity;
    }

    public Boolean glintOverride() {
        return glintOverride;
    }

    public void glintOverride(Boolean value) {
        this.glintOverride = value;
    }

    public Integer customModelData() {
        return customModelData;
    }

    public void customModelData(Integer value) {
        this.customModelData = value;
    }

    // -- stats ---------------------------------------------------------------

    public Integer maxDamage() {
        return maxDamage;
    }

    public void maxDamage(Integer value) {
        this.maxDamage = value;
    }

    public Integer damage() {
        return damage;
    }

    public void damage(Integer value) {
        this.damage = value;
    }

    public boolean unbreakable() {
        return unbreakable;
    }

    public void unbreakable(boolean value) {
        this.unbreakable = value;
    }

    public Integer repairCost() {
        return repairCost;
    }

    public void repairCost(Integer value) {
        this.repairCost = value;
    }

    public Integer maxStackSize() {
        return maxStackSize;
    }

    public void maxStackSize(Integer value) {
        this.maxStackSize = value;
    }

    public List<EnchantEntry> enchantments() {
        return enchantments;
    }

    public List<AttributeEntry> attributes() {
        return attributes;
    }

    // -- components ----------------------------------------------------------

    public Integer foodNutrition() {
        return foodNutrition;
    }

    public void foodNutrition(Integer value) {
        this.foodNutrition = value;
    }

    public Float foodSaturation() {
        return foodSaturation;
    }

    public void foodSaturation(Float value) {
        this.foodSaturation = value;
    }

    public boolean foodAlwaysEat() {
        return foodAlwaysEat;
    }

    public void foodAlwaysEat(boolean value) {
        this.foodAlwaysEat = value;
    }

    public Holder<net.minecraft.world.item.alchemy.Potion> potion() {
        return potion;
    }

    public void potion(Holder<net.minecraft.world.item.alchemy.Potion> value) {
        this.potion = value;
    }

    public boolean fireResistant() {
        return fireResistant;
    }

    public void fireResistant(boolean value) {
        this.fireResistant = value;
    }

    public boolean hideAttributes() {
        return hideAttributes;
    }

    public void hideAttributes(boolean value) {
        this.hideAttributes = value;
    }

    public boolean hideEnchantments() {
        return hideEnchantments;
    }

    public void hideEnchantments(boolean value) {
        this.hideEnchantments = value;
    }

    public boolean hideUnbreakable() {
        return hideUnbreakable;
    }

    public void hideUnbreakable(boolean value) {
        this.hideUnbreakable = value;
    }

    public boolean hideAdditionalTooltip() {
        return hideAdditionalTooltip;
    }

    public void hideAdditionalTooltip(boolean value) {
        this.hideAdditionalTooltip = value;
    }

    public boolean hideTooltip() {
        return hideTooltip;
    }

    public void hideTooltip(boolean value) {
        this.hideTooltip = value;
    }

    public Integer dyedColor() {
        return dyedColor;
    }

    public void dyedColor(Integer value) {
        this.dyedColor = value;
    }

    public List<com.itemsmith.ability.Ability> abilities() {
        return abilities;
    }

    public boolean soulbound() {
        return soulbound;
    }

    public void soulbound(boolean value) {
        this.soulbound = value;
    }

    public int expireHours() {
        return expireHours;
    }

    public void expireHours(int value) {
        this.expireHours = Math.max(0, value);
    }

    public boolean ownerLock() {
        return ownerLock;
    }

    public void ownerLock(boolean value) {
        this.ownerLock = value;
    }

    // -- raw data ------------------------------------------------------------

    /** The item's permanent look, or null when it has none. */
    public com.itemsmith.visual.Aura aura() {
        return aura;
    }

    public void aura(com.itemsmith.visual.Aura value) {
        this.aura = value;
    }

    /**
     * The aura, creating a default one on first touch.
     *
     * <p>Every control in the aura tab edits an object; making the first edit conjure one is
     * what lets the tab be a plain form instead of a form behind an "add an aura" button.</p>
     */
    public com.itemsmith.visual.Aura auraOrNew() {
        if (aura == null) aura = new com.itemsmith.visual.Aura();
        return aura;
    }

    /** The shape the item wears, or null for its own. */
    public com.itemsmith.visual.ItemSkin skin() {
        return skin;
    }

    public void skin(com.itemsmith.visual.ItemSkin value) {
        this.skin = value;
    }

    /** How the item introduces itself, or null when it says nothing. */
    public com.itemsmith.visual.ItemLabel label() {
        return label;
    }

    public void label(com.itemsmith.visual.ItemLabel value) {
        this.label = value;
    }

    /** The label, creating a default one on first touch, as with the aura. */
    public com.itemsmith.visual.ItemLabel labelOrNew() {
        if (label == null) label = new com.itemsmith.visual.ItemLabel();
        return label;
    }

    public String customDataSnbt() {
        return customDataSnbt;
    }

    /**
     * Accepts raw SNBT, remembering the parse error rather than rejecting the keystroke.
     *
     * <p>Refusing invalid text outright would make the field unusable: every value is
     * invalid halfway through being typed. The error is surfaced instead, and
     * {@link #customDataValid()} gates the apply.</p>
     */
    public void customDataSnbt(String text) {
        this.customDataSnbt = text;
        this.customDataError = null;
        if (text == null || text.isBlank()) return;

        try {
            net.minecraft.nbt.TagParser.parseTag(text);
        } catch (Exception e) {
            this.customDataError = e.getMessage();
        }
    }

    public String customDataError() {
        return customDataError;
    }

    public boolean customDataValid() {
        return customDataError == null;
    }

    // -- output --------------------------------------------------------------

    /**
     * The original with every edit made in the screen.
     *
     * <p>The fields hold only part of each component, so one is written only when what the
     * screen says about it has changed; anything else keeps what the fields cannot express.</p>
     */
    public ItemStack toStack() {
        if (untouched == null) {
            untouched = new EditorState(sessionId, original, grantedNodes).rebuild();
        }
        ItemStack rebuilt = rebuild();
        ItemStack stack = original.copy();

        java.util.Set<DataComponentType<?>> types =
                new java.util.LinkedHashSet<>(rebuilt.getComponents().keySet());
        types.addAll(untouched.getComponents().keySet());
        for (DataComponentType<?> type : types) {
            if (!java.util.Objects.equals(rebuilt.get(type), untouched.get(type)) || outdated(type)) {
                copy(rebuilt, stack, type);
            }
        }
        return stack;
    }

    /** Data an older version wrote that has to be rewritten even when nothing was touched. */
    private boolean outdated(DataComponentType<?> type) {
        if (type == DataComponents.CUSTOM_DATA) {
            return com.itemsmith.ability.LegacyEffects.needsMigration(original);
        }
        if (type != DataComponents.ATTRIBUTE_MODIFIERS) return false;

        ItemAttributeModifiers own = original.get(DataComponents.ATTRIBUTE_MODIFIERS);
        return own != null && own.modifiers().stream()
                .anyMatch(entry -> !com.itemsmith.editor.ModifierIds.keeps(entry.modifier().id()));
    }

    private static <T> void copy(ItemStack from, ItemStack to, DataComponentType<T> type) {
        applyOrRemove(to, type, from.get(type), false);
    }

    private ItemStack rebuild() {
        ItemStack stack = original.copy();

        // Written first so that everything below -- the name, the lore -- lands on top of what
        // Apotheosis stamps, rather than being overwritten by it.
        com.itemsmith.compat.apotheosis.ApotheosisCompat.apply(stack, gear);

        applyOrRemove(stack, DataComponents.CUSTOM_NAME,
                nameText.isEmpty() ? null : writtenName.rewrite(nameText, nameStops));
        applyOrRemove(stack, DataComponents.ITEM_NAME,
                itemNameText.isEmpty() ? null
                        : writtenItemName.rewrite(itemNameText, itemNameStops));
        applyOrRemove(stack, DataComponents.LORE,
                lore.isEmpty() ? null : new ItemLore(loreComponents()));
        applyOrRemove(stack, DataComponents.RARITY, rarity);
        applyOrRemove(stack, DataComponents.ENCHANTMENT_GLINT_OVERRIDE, glintOverride);
        applyOrRemove(stack, DataComponents.CUSTOM_MODEL_DATA,
                customModelData == null ? null : new CustomModelData(customModelData));

        // Outside these bounds the game cannot save the item, nor the player carrying it.
        applyOrRemove(stack, DataComponents.MAX_DAMAGE,
                maxDamage == null ? null : Math.max(1, maxDamage));
        applyOrRemove(stack, DataComponents.DAMAGE, damage);
        applyOrRemove(stack, DataComponents.REPAIR_COST, repairCost);
        applyOrRemove(stack, DataComponents.MAX_STACK_SIZE,
                maxStackSize == null ? null : Math.max(1, Math.min(99, maxStackSize)));

        if (unbreakable) {
            stack.set(DataComponents.UNBREAKABLE, new net.minecraft.world.item.component.Unbreakable(!hideUnbreakable));
        } else {
            stack.remove(DataComponents.UNBREAKABLE);
        }

        if (enchantments.isEmpty()) {
            applyOrRemove(stack, enchantmentsType, null);
        } else {
            ItemEnchantments.Mutable builder = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
            for (EnchantEntry entry : enchantments) {
                builder.set(entry.enchantment, entry.level);
            }
            stack.set(enchantmentsType,
                    builder.toImmutable().withTooltip(!hideEnchantments));
        }

        // Hiding the lines needs the component even with nothing in it: an empty one still
        // leaves the item its own modifiers, it only stops them being listed.
        if (attributes.isEmpty() && !hideAttributes) {
            applyOrRemove(stack, DataComponents.ATTRIBUTE_MODIFIERS, null);
        } else {
            ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
            // A modifier keeps its own id: the game prints a weapon's base damage differently by
            // it, and a mod that adds its bonus under that id would otherwise add it twice.
            java.util.Set<String> used = new java.util.HashSet<>();
            for (int i = 0; i < attributes.size(); i++) {
                AttributeEntry entry = attributes.get(i);
                String holder = entry.attribute.getRegisteredName();
                net.minecraft.resources.ResourceLocation id = entry.id;
                if (!com.itemsmith.editor.ModifierIds.keeps(id) || !used.add(holder + ' ' + id)) {
                    id = com.itemsmith.editor.ModifierIds.fresh(sessionId, i);
                }
                builder.add(entry.attribute,
                        new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                                id, entry.amount, entry.operation),
                        entry.slot);
            }
            stack.set(DataComponents.ATTRIBUTE_MODIFIERS,
                    builder.build().withTooltip(!hideAttributes));
        }

        applyComponents(stack);
        applyCustomData(stack);
        // Abilities and rules are written last: they live inside custom_data, so writing the
        // raw tag first and the managed structures second keeps both edits without either
        // clobbering the other.
        com.itemsmith.ability.AbilityStorage.write(stack, abilities);
        com.itemsmith.visual.AuraStorage.write(stack, aura);
        com.itemsmith.visual.LabelStorage.write(stack, label);
        com.itemsmith.visual.SkinStorage.write(stack, skin);
        com.itemsmith.rule.ItemRules.soulbound(stack, soulbound);
        com.itemsmith.rule.ItemRules.expireHours(stack, expireHours);
        com.itemsmith.rule.ItemRules.ownerLock(stack, ownerLock);
        return stack;
    }

    private List<AttributeEntry> defaults() {
        List<AttributeEntry> found = new ArrayList<>();
        for (ItemAttributeModifiers.Entry entry
                : original.getItem().getDefaultAttributeModifiers(original).modifiers()) {
            AttributeEntry own = new AttributeEntry(entry.attribute(),
                    entry.modifier().amount(), entry.modifier().operation(), entry.slot());
            own.id = entry.modifier().id();
            found.add(own);
        }
        return found;
    }

    private void applyComponents(ItemStack stack) {
        if (foodNutrition == null && foodSaturation == null && !foodAlwaysEat) {
            stack.remove(DataComponents.FOOD);
        } else {
            net.minecraft.world.food.FoodProperties own = original.get(DataComponents.FOOD);
            stack.set(DataComponents.FOOD, new net.minecraft.world.food.FoodProperties(
                    foodNutrition == null ? 0 : foodNutrition,
                    foodSaturation == null ? 0f : foodSaturation,
                    foodAlwaysEat,
                    own == null ? 1.6F : own.eatSeconds(), // 1.6 is the vanilla eating time
                    own == null ? Optional.empty() : own.usingConvertsTo(),
                    own == null ? List.of() : own.effects()));
        }

        net.minecraft.world.item.alchemy.PotionContents held =
                original.get(DataComponents.POTION_CONTENTS);
        if (potion == null && (held == null || held.potion().isPresent())) {
            applyOrRemove(stack, DataComponents.POTION_CONTENTS, null);
        } else {
            stack.set(DataComponents.POTION_CONTENTS,
                    new net.minecraft.world.item.alchemy.PotionContents(
                            Optional.ofNullable(potion),
                            held == null ? Optional.empty() : held.customColor(),
                            held == null ? List.of() : held.customEffects()));
        }

        unit(stack, DataComponents.FIRE_RESISTANT, fireResistant);
        unit(stack, DataComponents.HIDE_ADDITIONAL_TOOLTIP, hideAdditionalTooltip);
        unit(stack, DataComponents.HIDE_TOOLTIP, hideTooltip);

        applyOrRemove(stack, DataComponents.DYED_COLOR, dyedColor == null
                ? null : new net.minecraft.world.item.component.DyedItemColor(dyedColor, true));
    }

    /**
     * Writes the raw tag back.
     *
     * <p>Silently skipped when the text does not parse: the screen blocks the apply in that
     * case, and dropping the component instead would quietly destroy data the staff member
     * never meant to touch.</p>
     */
    private void applyCustomData(ItemStack stack) {
        if (!customDataValid()) return;

        if (customDataSnbt == null || customDataSnbt.isBlank() || "{}".equals(customDataSnbt.trim())) {
            stack.remove(DataComponents.CUSTOM_DATA);
            return;
        }

        try {
            stack.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(
                    net.minecraft.nbt.TagParser.parseTag(customDataSnbt)));
        } catch (Exception e) {
            // Unreachable: customDataValid() already parsed the same text.
        }
    }

    private static void unit(ItemStack stack,
                             net.minecraft.core.component.DataComponentType<net.minecraft.util.Unit> type,
                             boolean present) {
        if (present) {
            stack.set(type, net.minecraft.util.Unit.INSTANCE);
        } else {
            stack.remove(type);
        }
    }

    private static <T> void applyOrRemove(ItemStack stack, DataComponentType<T> type, T value) {
        applyOrRemove(stack, type, value, true);
    }

    /**
     * @param orDefault give a cleared field back what the item type has: a sword without the
     *                  enchantments component, empty as it is, can no longer be enchanted
     */
    private static <T> void applyOrRemove(ItemStack stack, DataComponentType<T> type, T value,
                                          boolean orDefault) {
        T set = value == null && orDefault ? stack.getItem().components().get(type) : value;
        if (set == null) {
            stack.remove(type);
        } else {
            stack.set(type, set);
        }
    }

    // -- helpers -------------------------------------------------------------

    private static Component colour(String text, List<Integer> stops) {
        if (stops.isEmpty()) return GradientBuilder.plain(text);
        if (stops.size() == 1) return GradientBuilder.solid(text, stops.get(0));
        return GradientBuilder.build(text, stops);
    }

    /**
     * Recovers the colour stops of an existing component.
     *
     * <p>A gradient written by this editor comes back as one segment per character, so the
     * distinct colours in order rebuild a usable stop list. It is an approximation -- a long
     * gradient collapses to its perceived stops -- which is exactly what a staff member
     * wants to see and adjust.</p>
     */
    private static List<Integer> extractStops(Component component) {
        List<Integer> stops = new ArrayList<>();
        component.visit((style, text) -> {
            TextColor color = style.getColor();
            if (color != null && (stops.isEmpty() || stops.get(stops.size() - 1) != color.getValue())) {
                stops.add(color.getValue());
            }
            return Optional.empty();
        }, Style.EMPTY);
        return stops;
    }
}
