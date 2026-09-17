package com.itemsmith.visual;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The path the editor's live preview actually takes.
 *
 * <p>The tag round trip was already covered, but the preview does not call it: it builds a
 * stack, writes the label onto it and hands the stack to the game's tooltip pipeline, which
 * reads the label back off it. Every step between the editor and the picture is in here,
 * because a change that survives {@code toTag} and dies in storage looks exactly like a
 * rendering bug.</p>
 */
class LabelLayoutStorageTest {

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        Class<?> loadingModList = Class.forName("net.neoforged.fml.loading.LoadingModList");
        loadingModList
                .getMethod("of", List.class, List.class, List.class, List.class, Map.class)
                .invoke(null, List.of(), List.of(), List.of(), List.of(), Map.of());

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ItemLabel themed() {
        ItemLabel label = new ItemLabel();
        label.theme(ItemLabel.Theme.ARCANE);
        return label;
    }

    @Test
    @DisplayName("a rearranged layout survives being written onto a stack and read back")
    void layoutSurvivesTheStack() {
        ItemLabel label = themed();

        // The gesture the editor makes: take the preset's rows, move one, keep the result.
        PanelLayout preset = label.panel();
        List<PanelLayout.Block> rows = new ArrayList<>(preset.rows());
        PanelLayout.Block moved = rows.remove(0);
        rows.add(moved);
        label.layout(preset.withRows(rows, preset.bodyIndex() - 1));

        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        LabelStorage.write(stack, label);

        ItemLabel read = LabelStorage.read(stack);
        assertNotNull(read, "the label never reached the stack");
        assertNotNull(read.layout(), "the rearranged rows never reached the stack");
        assertEquals(label.layout(), read.layout());
        assertEquals(label.panel(), read.panel());
    }

    @Test
    @DisplayName("every change the row editor can make reaches the stack")
    void everyEditReachesTheStack() {
        ItemLabel label = themed();
        PanelLayout base = label.panel();

        List<PanelLayout> edits = List.of(
                base.withWidth(base.width() + 12),
                base.withCorner(PanelLayout.Corner.PIN),
                base.withRows(List.of(PanelLayout.Block.rule(PanelLayout.Rule.DASHED)), 0),
                base.withRows(new ArrayList<>(base.rows()), 0));

        for (PanelLayout edit : edits) {
            label.layout(edit);

            ItemStack stack = new ItemStack(Items.STICK);
            LabelStorage.write(stack, label);

            assertEquals(edit, LabelStorage.read(stack).layout(), "lost on the way to the stack");
        }
    }

    @Test
    @DisplayName("without a preset chosen there is no label to carry a layout, and that shows")
    void withoutAThemeNothingIsStored() {
        // A label that says nothing is deliberately not stored, so an item carries no data it
        // could never draw. The consequence is that rearranging rows before picking a preset
        // has nowhere to go: the editor has to write a preset first, and this records why.
        ItemLabel label = new ItemLabel();
        label.layout(PanelPresets.of(ItemLabel.Theme.ARCANE));

        ItemStack stack = new ItemStack(Items.STICK);
        LabelStorage.write(stack, label);

        assertNull(LabelStorage.read(stack));
    }
}
