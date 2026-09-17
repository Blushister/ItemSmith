package com.itemsmith.ability;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the state that rides on the item.
 *
 * <p>The point of {@link ItemRuntime} is that a cooldown belongs to one particular stack and
 * follows it everywhere. The copy test below is the whole thesis: a scoreboard could not do
 * this, because a scoreboard tracks a player.</p>
 */
class ItemRuntimeTest {

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        Class<?> loadingModList = Class.forName("net.neoforged.fml.loading.LoadingModList");
        loadingModList
                .getMethod("of", List.class, List.class, List.class, List.class, Map.class)
                .invoke(null, List.of(), List.of(), List.of(), List.of(), Map.of());

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    @DisplayName("a fresh item has every ability ready")
    void freshItemIsReady() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);

        assertTrue(ItemRuntime.isReady(stack, "ability_0", System.currentTimeMillis()));
        assertEquals(0, ItemRuntime.remainingSeconds(stack, "ability_0",
                System.currentTimeMillis()));
    }

    @Test
    @DisplayName("starting a cooldown blocks the ability until it elapses")
    void cooldownBlocksThenClears() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        ItemRuntime.startCooldown(stack, "ability_0", 120);

        long now = System.currentTimeMillis();
        assertFalse(ItemRuntime.isReady(stack, "ability_0", now));
        assertTrue(ItemRuntime.remainingSeconds(stack, "ability_0", now) > 118);

        assertTrue(ItemRuntime.isReady(stack, "ability_0", now + 121_000L));
    }

    @Test
    @DisplayName("each ability on the item holds its own cooldown")
    void cooldownsAreIndependent() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        ItemRuntime.startCooldown(stack, "ability_0", 60);

        long now = System.currentTimeMillis();
        assertFalse(ItemRuntime.isReady(stack, "ability_0", now));
        assertTrue(ItemRuntime.isReady(stack, "ability_1", now));
    }

    @Test
    @DisplayName("state follows the stack through a copy -- the thing a scoreboard cannot do")
    void stateSurvivesCopy() {
        ItemStack original = new ItemStack(Items.NETHERITE_SWORD);
        ItemRuntime.startCooldown(original, "ability_0", 90);
        ItemRuntime.incrementCounter(original);
        ItemRuntime.incrementCounter(original);

        ItemStack moved = original.copy();

        assertEquals(2, ItemRuntime.counter(moved));
        assertFalse(ItemRuntime.isReady(moved, "ability_0", System.currentTimeMillis()));
    }

    @Test
    @DisplayName("the counter and the ability list coexist under the same root")
    void counterCoexistsWithAbilities() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);

        Ability ability = new Ability(Trigger.ON_HIT, Shape.TARGET);
        ability.actions().add(ActionStep.defaultFor(Action.DAMAGE));
        AbilityStorage.write(stack, List.of(ability));

        for (int i = 0; i < 25; i++) ItemRuntime.incrementCounter(stack);

        assertEquals(25, ItemRuntime.counter(stack));
        assertEquals(1, AbilityStorage.read(stack).size());
    }
}
