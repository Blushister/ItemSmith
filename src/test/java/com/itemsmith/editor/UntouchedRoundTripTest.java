package com.itemsmith.editor;

import com.itemsmith.client.state.EditorState;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.core.RegistryAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the staff member did not touch must come out of the editor as it went in. */
class UntouchedRoundTripTest {

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        Class.forName("net.neoforged.fml.loading.LoadingModList")
                .getMethod("of", List.class, List.class, List.class, List.class, Map.class)
                .invoke(null, List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static EditorState open(ItemStack stack) {
        return new EditorState(UUID.randomUUID(), stack, Set.of());
    }

    private static void assertKept(ItemStack stack) {
        ItemStack out = open(stack).toStack();
        assertTrue(ItemStack.isSameItemSameComponents(stack, out),
                () -> stack.getComponentsPatch() + " -> " + out.getComponentsPatch());
    }

    @Test
    void plainItemsComeOutAsTheyWentIn() {
        for (var item : List.of(Items.DIAMOND_SWORD, Items.DIAMOND_CHESTPLATE, Items.GOLDEN_APPLE,
                Items.POTION, Items.ENCHANTED_BOOK, Items.SHIELD, Items.LEATHER_BOOTS)) {
            assertKept(new ItemStack(item));
        }
    }

    @Test
    void stylesAndPotionEffectsSurvive() {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Aube").withStyle(s -> s.withItalic(true).withBold(true)));
        sword.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("a").withStyle(s -> s.withUnderlined(true)))));
        assertKept(sword);

        ItemStack potion = new ItemStack(Items.POTION);
        potion.set(DataComponents.POTION_CONTENTS,
                new PotionContents(Optional.empty(), Optional.of(0x123456), List.of()));
        assertKept(potion);
    }

    @Test
    void aRenameLeavesTheRestAlone() {
        ItemStack apple = new ItemStack(Items.GOLDEN_APPLE);
        EditorState state = open(apple);
        state.nameText("Pomme");
        ItemStack out = state.toStack();

        assertEquals(apple.get(DataComponents.FOOD), out.get(DataComponents.FOOD));
        assertEquals(apple.get(DataComponents.ENCHANTMENTS), out.get(DataComponents.ENCHANTMENTS));
    }

    @Test
    void editingFoodKeepsItsEffects() {
        ItemStack apple = new ItemStack(Items.GOLDEN_APPLE);
        EditorState state = open(apple);
        state.foodNutrition(9);

        assertEquals(apple.get(DataComponents.FOOD).effects(),
                state.toStack().get(DataComponents.FOOD).effects());
    }

    @Test
    void sharedIdsFromOlderVersionsAreRepaired() {
        ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
        chest.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
                .add(Attributes.ARMOR, new AttributeModifier(
                        net.minecraft.resources.ResourceLocation.parse("itemsmith:modifier_0"), 2,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.CHEST)
                .build());

        assertNotEquals("itemsmith:modifier_0", open(chest).toStack()
                .get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers().get(0).modifier().id().toString());
    }

    @Test
    void takingEverythingOffLeavesTheItemEnchantable() {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        var enchanted = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        enchanted.set(net.minecraft.core.Holder.direct(
                new net.minecraft.world.item.enchantment.Enchantment(Component.literal("x"), null, null, null)), 1);
        sword.set(DataComponents.ENCHANTMENTS, enchanted.toImmutable());
        EditorState state = open(sword);
        state.enchantments().clear();

        assertTrue(state.toStack().isEnchantable());
    }

    @Test
    void anEditedTextKeepsItsStyleAndItsNeighbours() {
        Component untouched = Component.literal("x").withStyle(s -> s.withStrikethrough(true))
                .append(Component.literal("y").withStyle(s -> s.withBold(true)));
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Aube").withStyle(s -> s.withBold(true).withItalic(true)));
        sword.set(DataComponents.LORE, new ItemLore(List.of(untouched,
                Component.literal("b").withStyle(s -> s.withUnderlined(true)))));

        EditorState state = open(sword);
        state.nameText("Soir");
        state.lore().get(1).text = "c";
        ItemStack out = state.toStack();

        var name = Component.empty().append(out.get(DataComponents.CUSTOM_NAME)).toFlatList().getFirst();
        assertEquals("Soir", name.getString());
        assertTrue(name.getStyle().isBold() && name.getStyle().isItalic());

        List<Component> lines = out.get(DataComponents.LORE).lines();
        assertEquals(untouched, lines.get(0));
        assertEquals("c", lines.get(1).getString());
        assertTrue(lines.get(1).toFlatList().getFirst().getStyle().isUnderlined());
    }

    @Test
    void whatTheEditorMakesCanAlwaysBeSaved() {
        for (int value : new int[]{-5, 0, 500}) {
            EditorState state = open(new ItemStack(Items.STICK));
            state.maxStackSize(value);
            assertTrue(EditValidator.validateSaveable(state.toStack(), RegistryAccess.EMPTY).ok());

            EditorState sword = open(new ItemStack(Items.IRON_SWORD));
            sword.maxDamage(value);
            assertTrue(EditValidator.validateSaveable(sword.toStack(), RegistryAccess.EMPTY).ok());
        }

        ItemStack broken = new ItemStack(Items.STICK);
        broken.set(DataComponents.MAX_STACK_SIZE, 500);
        assertEquals(EditValidator.KEY_UNSAVEABLE,
                EditValidator.validateSaveable(broken, RegistryAccess.EMPTY).messageKey());
    }
}
