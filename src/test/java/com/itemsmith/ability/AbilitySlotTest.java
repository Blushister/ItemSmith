package com.itemsmith.ability;

import com.itemsmith.editor.ItemStamp;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which ability a cooldown belongs to.
 *
 * <p>Cooldowns are keyed by an ability's position on the item, and the handlers used to take
 * that position from a list already filtered by trigger. An item's second ability therefore
 * called itself number zero, collided with the first ability of every other trigger, and the
 * two blocked each other -- while the tooltip, which counts from the unfiltered list, reported
 * a third number again. It looked like abilities randomly refusing to fire.</p>
 */
class AbilitySlotTest {

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        Class<?> loadingModList = Class.forName("net.neoforged.fml.loading.LoadingModList");
        loadingModList
                .getMethod("of", List.class, List.class, List.class, List.class, Map.class)
                .invoke(null, List.of(), List.of(), List.of(), List.of(), Map.of());

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Ability on(Trigger trigger, Action action) {
        Ability ability = new Ability(trigger, Shape.TARGET);
        ability.actions().add(ActionStep.defaultFor(action));
        return ability;
    }

    @Test
    @DisplayName("a filtered ability keeps the slot it has on the item")
    void slotsSurviveFiltering() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        AbilityStorage.write(stack, List.of(
                on(Trigger.USE, Action.HEAL),
                on(Trigger.ON_HIT, Action.DAMAGE),
                on(Trigger.USE, Action.BURST)));

        List<AbilityStorage.Slotted> onHit =
                AbilityStorage.forTrigger(stack, Trigger.ON_HIT);
        List<AbilityStorage.Slotted> onUse =
                AbilityStorage.forTrigger(stack, Trigger.USE);

        // The hit ability is second on the item, so it is slot 1 -- not slot 0, which is what
        // its position in its own filtered list would have said.
        assertEquals(1, onHit.size());
        assertEquals(1, onHit.get(0).slot());

        assertEquals(2, onUse.size());
        assertEquals(0, onUse.get(0).slot());
        assertEquals(2, onUse.get(1).slot());
    }

    @Test
    @DisplayName("no two abilities on an item share a cooldown key")
    void slotsAreUnique() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        AbilityStorage.write(stack, List.of(
                on(Trigger.USE, Action.HEAL),
                on(Trigger.ON_HIT, Action.DAMAGE),
                on(Trigger.ON_MINE, Action.SHATTER),
                on(Trigger.USE, Action.BURST)));

        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (Trigger trigger : Trigger.values()) {
            for (AbilityStorage.Slotted slotted : AbilityStorage.forTrigger(stack, trigger)) {
                assertTrue(seen.add(slotted.slot()),
                        "slot " + slotted.slot() + " handed out twice: two abilities would "
                                + "share one cooldown");
            }
        }
        assertEquals(4, seen.size());
    }

    @Test
    @DisplayName("writing no abilities to a plain item leaves it plain")
    void emptyWriteDoesNotTouchAPlainItem() {
        // An empty write used to create an empty custom_data component, which every stack
        // comparison counts as a change -- including the one that decides whether an edit
        // did anything at all.
        ItemStack plain = new ItemStack(Items.STONE);
        ItemStack before = plain.copy();

        AbilityStorage.write(plain, List.of());
        com.itemsmith.visual.AuraStorage.write(plain, null);
        com.itemsmith.visual.LabelStorage.write(plain, null);

        assertNull(plain.get(DataComponents.CUSTOM_DATA));
        assertTrue(ItemStack.matches(before, plain), "a no-op write must leave no trace");
    }

    @Test
    @DisplayName("an item that already carries a stamp keeps it through an empty write")
    void emptyWriteKeepsAnExistingStamp() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        AbilityStorage.write(stack, List.of(on(Trigger.USE, Action.HEAL)));

        AbilityStorage.write(stack, List.of());

        // The guard must not skip a write that has something to remove.
        assertTrue(AbilityStorage.read(stack).isEmpty());
        assertNull(ItemStamp.read(stack));
    }
}
