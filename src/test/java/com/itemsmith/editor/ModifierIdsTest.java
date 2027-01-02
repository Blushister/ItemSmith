package com.itemsmith.editor;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModifierIdsTest {

    @Test
    void twoEditsNeverShareAnId() {
        assertNotEquals(ModifierIds.fresh(UUID.randomUUID(), 0), ModifierIds.fresh(UUID.randomUUID(), 0));
    }

    @Test
    void sharedIdsFromOlderVersionsAreReplaced() {
        assertFalse(ModifierIds.keeps(ResourceLocation.parse("itemsmith:modifier_0")));
        assertFalse(ModifierIds.keeps(null));
    }

    @Test
    void everyOtherIdStays() {
        assertTrue(ModifierIds.keeps(ResourceLocation.parse("minecraft:armor.chestplate")));
        assertTrue(ModifierIds.keeps(ModifierIds.fresh(UUID.randomUUID(), 0)));
    }
}
