package com.itemsmith.editor;

import com.itemsmith.ability.Ability;
import com.itemsmith.ability.AbilityStorage;
import com.itemsmith.ability.Action;
import com.itemsmith.ability.ActionStep;
import com.itemsmith.ability.Shape;
import com.itemsmith.ability.Trigger;
import com.itemsmith.ability.Tuning;
import com.itemsmith.permission.PermissionNodes;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises the trust boundary.
 *
 * <p>Every case here is a way a client could try to get something it is not entitled to.
 * If one of these ever starts passing, an editor permission has quietly become an
 * arbitrary-item permission.</p>
 */
class EditValidatorTest {

    private static final EditValidator.Limits LIMITS = new EditValidator.Limits(100.0D, 255, 65535);
    private static final Set<String> ALL_NODES = Set.of(
            PermissionNodes.APPEARANCE, PermissionNodes.STATS,
            PermissionNodes.COMPONENTS, PermissionNodes.NBT);

    /**
     * Minecraft's registries have to exist before an {@link ItemStack} can.
     *
     * <p>{@code Bootstrap} reaches NeoForge's feature-flag loader, which in turn reads
     * {@code LoadingModList} -- null outside a real FML launch. Seeding it with empty lists
     * first is what lets these tests run under a plain JUnit launcher.</p>
     */
    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        Class<?> loadingModList = Class.forName("net.neoforged.fml.loading.LoadingModList");
        loadingModList
                .getMethod("of", List.class, List.class, List.class, List.class, Map.class)
                .invoke(null, List.of(), List.of(), List.of(), List.of(), Map.of());

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static EditSession sessionFor(ItemStack stack, Set<String> nodes) {
        return new EditSession(UUID.randomUUID(), 0, stack.copy(), nodes, System.currentTimeMillis());
    }

    // -- structural rules ----------------------------------------------------

    @Test
    @DisplayName("an empty submitted stack is refused")
    void emptyStackIsRefused() {
        ItemStack original = new ItemStack(Items.STICK);
        ValidationResult result = EditValidator.validate(
                ItemStack.EMPTY, sessionFor(original, ALL_NODES), ALL_NODES, LIMITS);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_EMPTY, result.messageKey());
    }

    @Test
    @DisplayName("swapping the base item is refused -- edit a stick, get a stick")
    void baseItemCannotChange() {
        ItemStack original = new ItemStack(Items.STICK);
        ItemStack edited = new ItemStack(Items.NETHERITE_SWORD);

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES), ALL_NODES, LIMITS);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_ITEM_CHANGED, result.messageKey());
    }

    @Test
    @DisplayName("a stack size beyond the item's maximum is refused")
    void countAboveMaxStackSizeIsRefused() {
        ItemStack original = new ItemStack(Items.STICK);
        ItemStack edited = new ItemStack(Items.STICK, 200);

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES), ALL_NODES, LIMITS);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_COUNT, result.messageKey());
    }

    @Test
    @DisplayName("a zero-count stack is refused")
    void zeroCountIsRefused() {
        ItemStack original = new ItemStack(Items.STICK);
        ItemStack edited = new ItemStack(Items.STICK);
        edited.setCount(0);

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES), ALL_NODES, LIMITS);

        assertFalse(result.ok());
        // A count of zero makes the stack empty, which is caught before the count rule.
        assertEquals(EditValidator.KEY_EMPTY, result.messageKey());
    }

    // -- permissions ---------------------------------------------------------

    @Test
    @DisplayName("renaming is accepted when the appearance node is held")
    void appearanceChangeIsAcceptedWithNode() {
        ItemStack original = new ItemStack(Items.STICK);
        ItemStack edited = original.copy();
        edited.set(DataComponents.CUSTOM_NAME, Component.literal("Wand"));

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES),
                Set.of(PermissionNodes.APPEARANCE), LIMITS);

        assertTrue(result.ok(), () -> "unexpected refusal: " + result.messageKey());
    }

    @Test
    @DisplayName("changing stats without the stats node is refused, naming the component")
    void statChangeWithoutNodeIsRefused() {
        ItemStack original = new ItemStack(Items.NETHERITE_SWORD);
        ItemStack edited = original.copy();
        edited.set(DataComponents.ATTRIBUTE_MODIFIERS, attackDamage(5.0D));

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES),
                Set.of(PermissionNodes.APPEARANCE), LIMITS);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_NO_PERMISSION, result.messageKey());
        assertEquals("minecraft:attribute_modifiers", result.detail());
    }

    @Test
    @DisplayName("an appearance-only editor cannot reach raw custom data either")
    void appearanceNodeDoesNotGrantNbt() {
        ItemStack original = new ItemStack(Items.STICK);
        ItemStack edited = original.copy();
        edited.set(DataComponents.RARITY, Rarity.EPIC);
        edited.set(DataComponents.MAX_STACK_SIZE, 99);

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES),
                Set.of(PermissionNodes.APPEARANCE), LIMITS);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_NO_PERMISSION, result.messageKey());
    }

    @Test
    @DisplayName("removing a component counts as a change and is gated too")
    void removingAComponentIsAlsoGated() {
        ItemStack original = new ItemStack(Items.STICK);
        original.set(DataComponents.RARITY, Rarity.EPIC);

        ItemStack edited = original.copy();
        edited.remove(DataComponents.RARITY);

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES), Set.of(), LIMITS);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_NO_PERMISSION, result.messageKey());
    }

    // -- numeric ceilings ----------------------------------------------------

    @Test
    @DisplayName("an attribute above the ceiling is refused even with the stats node")
    void attributeCapIsEnforced() {
        ItemStack original = new ItemStack(Items.NETHERITE_SWORD);
        ItemStack edited = original.copy();
        edited.set(DataComponents.ATTRIBUTE_MODIFIERS, attackDamage(9999.0D));

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES), ALL_NODES, LIMITS);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_ATTRIBUTE_CAP, result.messageKey());
    }

    @Test
    @DisplayName("a large negative attribute is capped as well -- the ceiling is absolute")
    void negativeAttributeIsAlsoCapped() {
        ItemStack original = new ItemStack(Items.NETHERITE_SWORD);
        ItemStack edited = original.copy();
        edited.set(DataComponents.ATTRIBUTE_MODIFIERS, attackDamage(-9999.0D));

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES), ALL_NODES, LIMITS);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_ATTRIBUTE_CAP, result.messageKey());
    }

    @Test
    @DisplayName("durability above the ceiling is refused")
    void durabilityCapIsEnforced() {
        ItemStack original = new ItemStack(Items.NETHERITE_SWORD);
        ItemStack edited = original.copy();
        edited.set(DataComponents.MAX_DAMAGE, 999_999);

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES), ALL_NODES, LIMITS);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_DURABILITY_CAP, result.messageKey());
    }

    // -- world state ---------------------------------------------------------

    @Test
    @DisplayName("an unchanged slot passes the anti-duplication check")
    void unchangedSlotIsAccepted() {
        ItemStack original = new ItemStack(Items.STICK);
        EditSession session = sessionFor(original, ALL_NODES);

        assertTrue(EditValidator.validateSlotUnchanged(original.copy(), session).ok());
    }

    @Test
    @DisplayName("an emptied slot is refused -- this is the duplication guard")
    void emptiedSlotIsRefused() {
        ItemStack original = new ItemStack(Items.STICK);
        EditSession session = sessionFor(original, ALL_NODES);

        ValidationResult result = EditValidator.validateSlotUnchanged(ItemStack.EMPTY, session);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_SLOT_CHANGED, result.messageKey());
    }

    @Test
    @DisplayName("a slot holding a different item is refused")
    void substitutedSlotIsRefused() {
        ItemStack original = new ItemStack(Items.STICK);
        EditSession session = sessionFor(original, ALL_NODES);

        ValidationResult result =
                EditValidator.validateSlotUnchanged(new ItemStack(Items.DIAMOND), session);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_SLOT_CHANGED, result.messageKey());
    }

    // -- session lifetime ----------------------------------------------------

    @Test
    @DisplayName("a session past its timeout reports itself expired")
    void sessionExpires() {
        long openedAt = System.currentTimeMillis() - 700_000L;
        EditSession session = new EditSession(
                UUID.randomUUID(), 0, new ItemStack(Items.STICK), ALL_NODES, openedAt);

        assertTrue(session.isExpired(System.currentTimeMillis(), 600));
        assertFalse(session.isExpired(System.currentTimeMillis(), 3600));
    }

    // -- abilities vs raw NBT ------------------------------------------------

    private static Ability burstOnHit() {
        Ability ability = new Ability(Trigger.ON_HIT, Shape.TARGET);
        ability.actions().add(ActionStep.defaultFor(Action.BURST));
        return ability;
    }

    @Test
    @DisplayName("changing only abilities needs the ability node, not raw NBT")
    void abilityOnlyChangeNeedsAbilityNode() {
        ItemStack original = new ItemStack(Items.NETHERITE_SWORD);
        ItemStack edited = original.copy();
        AbilityStorage.write(edited, List.of(burstOnHit()));

        assertEquals(Set.of(PermissionNodes.ABILITIES),
                EditValidator.customDataNodes(original, edited));

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES),
                Set.of(PermissionNodes.ABILITIES), LIMITS);

        assertTrue(result.ok(), () -> "unexpected refusal: " + result.messageKey());
    }

    @Test
    @DisplayName("adding an aura asks for the visuals node and nothing wider")
    void auraNeedsOnlyTheVisualsNode() {
        ItemStack original = new ItemStack(Items.NETHERITE_SWORD);
        ItemStack edited = original.copy();
        com.itemsmith.visual.AuraStorage.write(edited, new com.itemsmith.visual.Aura());

        // The whole reason visuals is its own node: sparkles must not cost the keys to
        // arbitrary NBT, nor be bundled with the power to compose an explosion.
        assertEquals(Set.of(PermissionNodes.VISUALS),
                EditValidator.customDataNodes(original, edited));

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES),
                Set.of(PermissionNodes.VISUALS), LIMITS);

        assertTrue(result.ok(), () -> "unexpected refusal: " + result.messageKey());
    }

    @Test
    @DisplayName("changing the skin asks for the appearance node, like a rename")
    void skinIsAnAppearanceChange() {
        ItemStack original = new ItemStack(Items.NETHERITE_SWORD);
        ItemStack edited = original.copy();
        com.itemsmith.visual.SkinStorage.write(edited, com.itemsmith.visual.ItemSkin.CROWN);

        // Not visuals, not NBT: whoever may rename an item may reshape it, and nobody else.
        assertEquals(Set.of(PermissionNodes.APPEARANCE),
                EditValidator.customDataNodes(original, edited));

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES),
                Set.of(PermissionNodes.APPEARANCE), LIMITS);

        assertTrue(result.ok(), () -> "unexpected refusal: " + result.messageKey());
    }

    @Test
    @DisplayName("an ability-only editor cannot smuggle arbitrary NBT alongside it")
    void otherCustomDataStillNeedsNbtNode() {
        ItemStack original = new ItemStack(Items.NETHERITE_SWORD);
        ItemStack edited = original.copy();
        AbilityStorage.write(edited, List.of(burstOnHit()));
        CustomData.update(DataComponents.CUSTOM_DATA, edited,
                tag -> tag.putString("smuggled", "payload"));

        assertTrue(EditValidator.customDataNodes(original, edited)
                .contains(PermissionNodes.NBT));

        ValidationResult result = EditValidator.validate(
                edited, sessionFor(original, ALL_NODES),
                Set.of(PermissionNodes.ABILITIES), LIMITS);

        assertFalse(result.ok());
        assertEquals(EditValidator.KEY_NO_PERMISSION, result.messageKey());
    }

    @Test
    @DisplayName("an ability survives a round trip with its chain and tunings intact")
    void abilityRoundTrip() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);

        Ability ability = new Ability(Trigger.SNEAK_USE, Shape.AURA);
        ability.actions().add(new ActionStep(Action.HEAL, 3.0D, 0, ""));
        ability.actions().add(new ActionStep(Action.BREW, 2.0D, 12, "minecraft:speed"));
        ability.tuning(Tuning.RADIUS, 7.0D);
        ability.tuning(Tuning.COOLDOWN, 45.0D);
        AbilityStorage.write(stack, List.of(ability));

        List<Ability> read = AbilityStorage.read(stack);

        assertEquals(1, read.size());
        assertEquals(Trigger.SNEAK_USE, read.get(0).trigger());
        assertEquals(Shape.AURA, read.get(0).shape());
        assertEquals(2, read.get(0).actions().size());
        assertEquals("minecraft:speed", read.get(0).actions().get(1).argument());
        assertEquals(7.0D, read.get(0).tuning(Tuning.RADIUS));
        assertEquals(45.0D, read.get(0).tuning(Tuning.COOLDOWN));
    }

    @Test
    @DisplayName("clearing the ability list removes the itemsmith root entirely")
    void clearingAbilitiesRemovesRoot() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        AbilityStorage.write(stack, List.of(burstOnHit()));
        AbilityStorage.write(stack, List.of());

        assertTrue(AbilityStorage.read(stack).isEmpty());
        assertFalse(AbilityStorage.mayHaveAbilities(stack));
    }

    @Test
    @DisplayName("a tuning beyond its bounds is clamped when the tag is read")
    void tuningsAreClampedOnRead() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);

        Ability ability = burstOnHit();
        ability.tuning(Tuning.FORCE, 9999.0D);
        AbilityStorage.write(stack, List.of(ability));

        assertEquals(Tuning.FORCE.max(),
                AbilityStorage.read(stack).get(0).tuning(Tuning.FORCE));
    }

    // -- helpers -------------------------------------------------------------

    private static ItemAttributeModifiers attackDamage(double amount) {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(
                                ResourceLocation.fromNamespaceAndPath("itemsmith", "test_modifier"),
                                amount,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    @Test
    @DisplayName("a cooldown written while the editor is open does not read as a moved item")
    void runtimeStateIsNotAChange() {
        ItemStack original = new ItemStack(Items.STICK);
        EditSession session = sessionFor(original, ALL_NODES);

        ItemStack live = original.copy();
        com.itemsmith.ability.ItemRuntime.startCooldown(live, "ability_0", 5);
        com.itemsmith.ability.ItemRuntime.incrementCounter(live);
        assertTrue(EditValidator.validateSlotUnchanged(live, session).ok());
    }

    @Test
    @DisplayName("an edit cannot multiply the stack")
    void raisedCountIsRefused() {
        ItemStack original = new ItemStack(Items.STICK);
        ItemStack edited = original.copy();
        edited.setCount(64);
        assertEquals(EditValidator.KEY_COUNT, EditValidator.validate(
                edited, sessionFor(original, ALL_NODES), ALL_NODES, LIMITS).messageKey());
    }
}
