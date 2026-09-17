package com.itemsmith.editor;

import com.itemsmith.ability.Ability;
import com.itemsmith.ability.AbilityStorage;
import com.itemsmith.ability.Action;
import com.itemsmith.ability.ActionStep;
import com.itemsmith.ability.Shape;
import com.itemsmith.ability.Trigger;
import com.itemsmith.rule.ItemRules;
import com.mojang.authlib.GameProfile;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Guards the one thing the stamp must never do: destroy what shares its root.
 *
 * <p>The stamp, the ability list, the item rules and the runtime cooldowns all live under
 * the same {@code itemsmith} key in {@code custom_data}. Writing the stamp as a fresh
 * compound wiped every one of them on every apply -- silently, and after validation had
 * already passed.</p>
 */
class ItemStampTest {

    private static final UUID AUTHOR_ID = UUID.fromString("00000000-0000-0000-0000-0000000000aa");

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        Class<?> loadingModList = Class.forName("net.neoforged.fml.loading.LoadingModList");
        loadingModList
                .getMethod("of", List.class, List.class, List.class, List.class, Map.class)
                .invoke(null, List.of(), List.of(), List.of(), List.of(), Map.of());

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ServerPlayer author() {
        ServerPlayer player = mock(ServerPlayer.class);
        when(player.getGameProfile()).thenReturn(new GameProfile(AUTHOR_ID, "Curveo"));
        when(player.getUUID()).thenReturn(AUTHOR_ID);
        return player;
    }

    private static Ability freezeOnHit() {
        Ability ability = new Ability(Trigger.ON_HIT, Shape.TARGET);
        ability.actions().add(new ActionStep(Action.FREEZE, 0.0D, 8, ""));
        return ability;
    }

    @Test
    @DisplayName("stamping an item keeps the abilities already built on it")
    void stampPreservesAbilities() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);

        Ability burst = new Ability(Trigger.USE, Shape.BLAST);
        burst.actions().add(ActionStep.defaultFor(Action.BURST));
        AbilityStorage.write(stack, List.of(burst, freezeOnHit()));

        ItemStamp.apply(stack, author());

        List<Ability> abilities = AbilityStorage.read(stack);
        assertEquals(2, abilities.size());
        assertEquals(Trigger.USE, abilities.get(0).trigger());
        assertEquals(Shape.TARGET, abilities.get(1).shape());
        assertEquals(8, abilities.get(1).actions().get(0).duration());
    }

    @Test
    @DisplayName("stamping records the author and an edit id")
    void stampRecordsAuthor() {
        ItemStack stack = new ItemStack(Items.STICK);

        UUID editId = ItemStamp.apply(stack, author());
        CompoundTag stamp = ItemStamp.read(stack);

        assertNotNull(stamp);
        assertEquals("Curveo", stamp.getString(ItemStamp.KEY_AUTHOR));
        assertEquals(AUTHOR_ID.toString(), stamp.getString(ItemStamp.KEY_AUTHOR_ID));
        assertEquals(editId.toString(), stamp.getString(ItemStamp.KEY_EDIT_ID));
        assertTrue(stamp.getLong(ItemStamp.KEY_TIMESTAMP) > 0L);
    }

    @Test
    @DisplayName("re-stamping keeps the rules and the owner an item was already bound to")
    void stampPreservesRules() {
        UUID owner = UUID.fromString("00000000-0000-0000-0000-0000000000bb");
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);

        ItemRules.soulbound(stack, true);
        ItemRules.ownerLock(stack, true);
        ItemRules.expireHours(stack, 48);
        ItemRules.bindOwner(stack, owner);

        ItemStamp.apply(stack, author());

        assertTrue(ItemRules.soulbound(stack));
        assertTrue(ItemRules.ownerLock(stack));
        assertEquals(48, ItemRules.expireHours(stack));
        assertEquals(owner.toString(), ItemRules.owner(stack));
    }
}
