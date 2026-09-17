package com.itemsmith.visual;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sound layers, as data.
 *
 * <p>Whether they are audible needs a client. What can be pinned here is that an item keeps
 * exactly the layers it was given, that a silent item stays silent, and that every layer names
 * a real vanilla sound -- a typo in one of those ids would not fail anywhere except in a
 * player's ears, as nothing.</p>
 */
class AuraSoundTest {

    @Test
    @DisplayName("an aura is silent until a layer is switched on")
    void silentByDefault() {
        assertTrue(new Aura().sounds().isEmpty());
        assertFalse(Aura.fromTag(new Aura().toTag()).sounds(AuraSound.HUM));
    }

    @Test
    @DisplayName("several layers survive a round trip, and only those")
    void layersRoundTrip() {
        Aura aura = new Aura();
        aura.sound(AuraSound.HUM, true);
        aura.sound(AuraSound.HEARTBEAT, true);
        aura.sound(AuraSound.CHIME, true);
        aura.sound(AuraSound.CHIME, false);

        Aura read = Aura.fromTag(aura.toTag());

        assertEquals(EnumSet.of(AuraSound.HUM, AuraSound.HEARTBEAT), read.sounds());
        assertFalse(read.sounds(AuraSound.CHIME), "a layer switched off again must not linger");
    }

    @Test
    @DisplayName("a layer this build does not know is dropped, not fatal")
    void unknownLayerIsIgnored() {
        CompoundTag tag = new Aura().toTag();
        ListTag list = new ListTag();
        list.add(StringTag.valueOf("hum"));
        list.add(StringTag.valueOf("theremin"));
        tag.put("sounds", list);

        Aura read = Aura.fromTag(tag);

        assertEquals(EnumSet.of(AuraSound.HUM), read.sounds());
    }

    @Test
    @DisplayName("every layer points at a vanilla sound event, and repeats often enough to read")
    void layersAreWellFormed() {
        for (AuraSound layer : AuraSound.values()) {
            assertTrue(layer.soundId().startsWith("minecraft:"),
                    layer + " should name a vanilla sound: " + layer.soundId());
            assertTrue(layer.interval() >= 20 && layer.interval() <= 200,
                    layer + " repeats on a beat a person can follow");
            assertTrue(layer.volume() > 0 && layer.volume() <= 1,
                    layer + " must be audible without being loud");
        }
    }
}
