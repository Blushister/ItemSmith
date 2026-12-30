package com.itemsmith.visual;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What has to hold for an aura to be safe to render.
 *
 * <p>An aura is read on the client from data that reached it inside an item, so it can have
 * been written by hand or by an older build. The renderer trusts the numbers it is given --
 * that is what keeps it cheap -- so the repair has to happen on the way in, here.</p>
 */
class AuraTest {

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
    @DisplayName("an aura survives a round trip through a tag unchanged")
    void roundTrip() {
        Aura aura = new Aura();
        aura.particle("minecraft:flame");
        aura.pattern(AuraPattern.SPIRAL);
        aura.density(7);
        aura.color(0x3399FF);
        aura.radius(1.25D);
        aura.speed(0.5D);
        aura.held(false);
        aura.worn(true);

        Aura read = Aura.fromTag(aura.toTag());

        assertEquals("minecraft:flame", read.particle());
        assertEquals(AuraPattern.SPIRAL, read.pattern());
        assertEquals(7, read.density());
        assertEquals(0x3399FF, read.color());
        assertEquals(1.25D, read.radius(), 0.0001D);
        assertEquals(0.5D, read.speed(), 0.0001D);
        assertFalse(read.held());
        assertTrue(read.worn());
    }

    @Test
    @DisplayName("a hand-written aura cannot ask for more than the renderer will give")
    void absurdValuesAreClamped() {
        CompoundTag tag = new CompoundTag();
        tag.putString("particle", "minecraft:flame");
        tag.putInt("density", 100_000);
        tag.putDouble("radius", 512.0D);
        tag.putDouble("speed", -40.0D);

        Aura aura = Aura.fromTag(tag);

        // The point is not the exact numbers but that a tag cannot buy frame time.
        assertEquals(Aura.MAX_DENSITY, aura.density());
        assertEquals(Aura.MAX_RADIUS, aura.radius(), 0.0001D);
        assertEquals(Aura.MIN_SPEED, aura.speed(), 0.0001D);
    }

    @Test
    @DisplayName("an unreadable pattern falls back instead of vanishing")
    void unknownPatternFallsBack() {
        CompoundTag tag = new CompoundTag();
        tag.putString("pattern", "cartwheel");

        assertEquals(AuraPattern.HALO, Aura.fromTag(tag).pattern());
    }

    @Test
    @DisplayName("an aura shown nowhere is not stored at all")
    void invisibleAuraIsNotWritten() {
        Aura aura = new Aura();
        aura.held(false);
        aura.worn(false);
        aura.dropped(false);

        assertFalse(aura.visible());

        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        AuraStorage.write(stack, aura);

        assertNull(AuraStorage.read(stack));
        assertNull(stack.get(DataComponents.CUSTOM_DATA));
    }

    @Test
    @DisplayName("writing an aura leaves the rest of custom_data alone")
    void writeDoesNotClobber() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        CustomData.update(DataComponents.CUSTOM_DATA, stack,
                tag -> tag.putString("someothermod", "value"));

        AuraStorage.write(stack, new Aura());

        assertNotNull(AuraStorage.read(stack));
        assertEquals("value",
                stack.get(DataComponents.CUSTOM_DATA).copyTag().getString("someothermod"));
    }

    @Test
    @DisplayName("the particle an aura starts with is one a tint applies to")
    void defaultParticleAcceptsATint() {
        // The colour controls are dead for a particle that carries its own colour, so starting
        // on one made the whole tint section look broken before it had been tried.
        assertTrue(Aura.DEFAULT_PARTICLE.startsWith("itemsmith:"),
                "the default must be one of ours, which are the ones that can be recoloured");
        assertTrue(com.itemsmith.visual.ItemsmithParticles.IDS.contains(Aura.DEFAULT_PARTICLE));
    }

    @Test
    @DisplayName("a plain item is rejected without reading a tag")
    void plainItemIsRejectedCheaply() {
        assertFalse(AuraStorage.mayHaveAura(new ItemStack(Items.STONE)));
        assertFalse(AuraStorage.mayHaveAura(ItemStack.EMPTY));
    }

    @Test
    @DisplayName("a place keeps its own look, and only that place")
    void placeKeepsItsOwnLook() {
        Aura aura = new Aura();
        aura.density(3);
        aura.separate(Aura.Place.DROPPED).density(9);

        Aura back = Aura.fromTag(aura.toTag());

        assertEquals(9, back.at(Aura.Place.DROPPED).density());
        assertEquals(3, back.at(Aura.Place.HELD).density());
        assertFalse(back.at(Aura.Place.DROPPED).hasOwn(Aura.Place.DROPPED));

        back.share(Aura.Place.DROPPED);
        assertEquals(3, back.at(Aura.Place.DROPPED).density());
    }

    @Test
    @DisplayName("looks written by hand do not nest")
    void looksDoNotNest() {
        CompoundTag inner = new Aura().toTag();
        inner.put("own_held", new Aura().toTag());
        CompoundTag tag = new Aura().toTag();
        tag.put("own_worn", inner);

        assertFalse(Aura.fromTag(tag).at(Aura.Place.WORN).hasOwn(Aura.Place.HELD));
    }

}
