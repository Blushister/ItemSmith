package com.itemsmith.editor;

import com.itemsmith.client.state.EditorState;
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
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The lineage has to survive a full trip through the editor.
 *
 * <p>It is written on the server and read back on the server, but between the two it passes
 * through the client's working copy, which rebuilds the stack component by component. If any
 * step there drops it, every pass through the editor mints a new identity and the journal
 * shows one sword as five unrelated items.</p>
 */
class LineageRoundTripTest {

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        Class<?> loadingModList = Class.forName("net.neoforged.fml.loading.LoadingModList");
        loadingModList
                .getMethod("of", List.class, List.class, List.class, List.class, Map.class)
                .invoke(null, List.of(), List.of(), List.of(), List.of(), Map.of());

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ItemStack stamped(String lineage) {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> {
            CompoundTag stamp = new CompoundTag();
            stamp.putString(ItemStamp.KEY_EDIT_ID, "previous-edit");
            stamp.putString(ItemStamp.KEY_LINEAGE, lineage);
            stamp.putString(ItemStamp.KEY_AUTHOR, "Alice");
            root.put(ItemStamp.ROOT, stamp);
        });
        return stack;
    }

    @Test
    @DisplayName("re-editing an item keeps the identity it was given the first time")
    void lineageSurvivesTheEditorRoundTrip() {
        ItemStack incoming = stamped("L1");

        EditorState state = new EditorState(UUID.randomUUID(), incoming, Set.of());
        ItemStack outgoing = state.toStack();

        assertEquals("L1", ItemStamp.lineageOf(outgoing));
    }

    @Test
    @DisplayName("a rename does not cost the item its identity")
    void lineageSurvivesAnAppearanceEdit() {
        EditorState state = new EditorState(UUID.randomUUID(), stamped("L1"), Set.of());
        state.nameText("Lame d'Aube");

        assertEquals("L1", ItemStamp.lineageOf(state.toStack()));
    }
}
