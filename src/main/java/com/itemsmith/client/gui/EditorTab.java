package com.itemsmith.client.gui;

import com.itemsmith.client.state.EditorState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * One tab of the editor.
 *
 * <p>A tab places its own widgets and draws its own captions inside the rectangle it is
 * handed; it never touches the header, the preview or the footer. Adding the Stats,
 * Components or raw-NBT tabs later means writing a class and registering it in
 * {@link EditorScreen} -- the network layer and the validator stay untouched.</p>
 */
@OnlyIn(Dist.CLIENT)
public interface EditorTab {

    /** Translation key of the tab label. */
    String labelKey();

    /** Permission node required to change anything in this tab. */
    String requiredNode();

    /**
     * A chance to settle the state before anything is measured.
     *
     * <p>For the one thing a tab may legitimately change on its own: a row that has to exist
     * before it can be arranged. Doing it in {@code layout} instead left the height already
     * measured for one row fewer, so the pane came out short and the list sat wrong until
     * something else forced a second pass.</p>
     */
    default void prepare(EditorState state) {
    }

    /**
     * Height this tab needs to show everything at the given width.
     *
     * <p>The screen compares it to the space actually available and scrolls the difference.
     * A tab must therefore report what it wants, never what it was given: a tab that lies
     * about its height is a tab that paints over the footer.</p>
     */
    int requiredHeight(EditorState state, int width);

    /**
     * Creates and registers the tab's widgets.
     *
     * <p>Called from {@code init()}, and again whenever the tab's structure changes -- a
     * lore line added or removed, for instance. Everything positional lives here.</p>
     */
    void layout(EditorScreen screen, EditorState state, int x, int y, int width, int height);

    /** Draws the static parts: captions, rules, anything that is not a widget. */
    void renderContent(GuiGraphics g, Font font, EditorState state, int mouseX, int mouseY);

    /**
     * A press the widgets did not want.
     *
     * <p>Offered after the widgets have refused it, so a tab can pick up a gesture that is
     * not a control: dragging a row out of a list, for instance, which no single widget can
     * own because it ends somewhere none of them is.</p>
     *
     * @return true when the tab took it
     */
    default boolean tabMouseClicked(EditorScreen screen, EditorState state,
                                    double mouseX, double mouseY, int button) {
        return false;
    }

    /** The pointer moving with a button held. */
    default boolean tabMouseDragged(EditorScreen screen, EditorState state,
                                    double mouseX, double mouseY, int button) {
        return false;
    }

    /** The button coming back up, wherever it happens to be. */
    default boolean tabMouseReleased(EditorScreen screen, EditorState state,
                                     double mouseX, double mouseY, int button) {
        return false;
    }
}
