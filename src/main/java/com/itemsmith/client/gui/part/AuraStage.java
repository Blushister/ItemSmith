package com.itemsmith.client.gui.part;

import com.itemsmith.client.gui.EditorScreen;
import com.itemsmith.client.gui.Metrics;
import com.itemsmith.client.gui.Theme;
import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.state.EditorState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import com.itemsmith.visual.Aura;
import com.itemsmith.visual.AuraGeometry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The aura, drawn flat, with the item at the right size beside it.
 *
 * <p>Composing an effect used to mean applying it, closing the screen, looking, reopening and
 * adjusting -- once per change. The figure here comes from {@link AuraGeometry}, the same
 * formulas the world uses, so it is not a drawing of what the result is supposed to be.</p>
 *
 * <p>It is a part rather than a tab because it belongs beside the controls that change it.
 * Settings in one tab and their preview in another is the same split that had the tooltip
 * spread over two places, and it reads as two subjects rather than one.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class AuraStage {

    private static final int CAPTION_H = Metrics.CAPTION;
    private static final int FIELD_H = Metrics.FIELD;
    private static final int STAGE_H = 104;

    /**
     * How much of the box the figure is allowed to fill.
     *
     * <p>The zoom is worked out per frame rather than fixed. A held aura is a fifth of a block
     * across, which at any honest blocks-to-pixels ratio is a dozen pixels in the middle of an
     * empty box -- the shape was right and unreadable, which reads as wrong.</p>
     */
    private static final double FILL = 0.40D;

    /** Bounds on the zoom, so an empty frame or a huge one still produces a picture. */
    private static final double MIN_SCALE = 30.0D;
    private static final double MAX_SCALE = 900.0D;

    /** A sword is about this tall. Used to draw the icon at the same scale as the figure. */
    private static final double ITEM_SIZE = 0.55D;

    /** A stand-in blade length, since there is no measured item to ask. */
    private static final double BLADE = 0.55D;

    /** Frames kept on screen, so a pattern reads as motion rather than as a snapshot. */
    private static final int TRAIL_FRAMES = 7;

    private final RandomSource random = RandomSource.create(1234L);
    private final List<double[]> trail = new ArrayList<>();

    /**
     * Which context the stage is showing.
     *
     * <p>An aura is a different size and shape in each -- wrapped tight along a blade, loose
     * around a wearer, halved on the ground -- so a preview that showed only one of them would
     * be right a third of the time and misleading the rest.</p>
     */
    private AuraGeometry.Context where = AuraGeometry.Context.HELD;

    private int x;
    private int y;
    private int width;

    /** What this part needs, caption and context row included. */
    public static int height() {
        return CAPTION_H + STAGE_H + 3 + FIELD_H;
    }

    /** Held, worn, on the ground: the three ways an aura is seen. */
    public void layout(EditorScreen screen, int left, int top, int paneWidth) {
        this.x = left;
        this.y = top + CAPTION_H;
        this.width = paneWidth;

        AuraGeometry.Context[] all = AuraGeometry.Context.values();
        int contextY = this.y + STAGE_H + 3;
        int cellW = (paneWidth - (all.length - 1) * 3) / all.length;

        for (int i = 0; i < all.length; i++) {
            AuraGeometry.Context context = all[i];
            int bx = left + i * (cellW + 3);

            Component text = Component.translatable(
                    "itemsmith.aura." + context.name().toLowerCase(Locale.ROOT));

            SmithButton button = context == where
                    ? SmithButton.accent(bx, contextY, cellW, FIELD_H, text, () -> {})
                    : SmithButton.neutral(bx, contextY, cellW, FIELD_H, text, () -> {
                        where = context;
                        trail.clear();
                        screen.refreshLayout();
                    });
            screen.addTabWidget(button);
        }
    }

    /**
     * Draws the figure.
     *
     * <p>A few frames are kept and drawn fading, because most patterns are only legible in
     * motion -- a halo and a ribbon produce the same ring in any single instant.</p>
     */
    public void render(GuiGraphics g, Font font, EditorState state, ItemStack preview) {
        Theme.section(g, font, translate("itemsmith.preview.aura"), x, y - CAPTION_H, width);

        g.fill(x, y, x + width, y + STAGE_H, Theme.SLOT_BG);
        Theme.sunken(g, x, y, width, STAGE_H);

        Aura shared = state.aura();
        Aura aura = shared == null ? null : shared.at(Aura.Place.valueOf(where.name()));
        if (aura == null) {
            g.drawString(font, translate("itemsmith.preview.no_aura"), x + 6, y + 6,
                    Theme.TEXT_MUTE, true);
            return;
        }

        int cx = x + width / 2;
        int cy = y + STAGE_H / 2;

        long tick = Minecraft.getInstance().level == null
                ? System.currentTimeMillis() / 50 : Minecraft.getInstance().level.getGameTime();

        // The same call the world makes, context included. Emitting the raw figure here was
        // what made the preview show an item lying on the ground whatever it was doing.
        List<double[]> frame = new ArrayList<>();
        AuraGeometry.emit(aura, where, tick, true, BLADE, random,
                (px, py, pz, mx, my, mz) -> frame.add(new double[]{px, py, pz}));

        trail.add(0, flatten(frame));
        while (trail.size() > TRAIL_FRAMES) trail.remove(trail.size() - 1);

        double scale = zoom(width);
        int colour = aura.color() == Aura.NO_COLOR ? 0xFFFFFF : aura.color();

        g.enableScissor(x + 1, y + 1, x + width - 1, y + STAGE_H - 1);

        // The item underneath, drawn at the same scale as the figure and turned so its blade
        // runs the way the figure does. Without it the aura has no size the eye can judge, and
        // at the wrong scale it would be a lie about how much of the weapon is covered. The
        // stack as edited, skin included: the aura around the item's old shape would be a
        // preview of a different item.
        if (!preview.isEmpty()) {
            float k = (float) (ITEM_SIZE * scale / 16.0D);

            g.pose().pushPose();
            g.pose().translate(cx, cy, 0);
            // A GUI sword sprite lies along the diagonal; the figure runs along +y.
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(45));
            g.pose().scale(k, k, k);
            g.renderFakeItem(preview, -8, -8);
            g.pose().popPose();
        }

        for (int age = trail.size() - 1; age >= 0; age--) {
            double[] points = trail.get(age);
            int alpha = (int) (0xFF * (1.0D - age / (double) TRAIL_FRAMES));

            for (int i = 0; i + 1 < points.length; i += 2) {
                int px = cx + (int) Math.round(points[i] * scale);
                // Screen y grows downward; the world's does not.
                int py = cy - (int) Math.round(points[i + 1] * scale);
                g.fill(px, py, px + 2, py + 2, (alpha << 24) | colour);
            }
        }
        g.disableScissor();
    }

    /**
     * Blocks to pixels, fitted to what is actually on screen.
     *
     * <p>Measured across every kept frame rather than the newest one, so a pattern that beats
     * -- a pulse, a heartbeat -- does not make the whole picture breathe in and out.</p>
     */
    private double zoom(int boxWidth) {
        double extent = 0.05D;

        for (double[] points : trail) {
            for (int i = 0; i + 1 < points.length; i += 2) {
                extent = Math.max(extent, Math.abs(points[i]));
                extent = Math.max(extent, Math.abs(points[i + 1]));
            }
        }
        // Never smaller than the item itself: a figure tighter than the sword should look
        // tight, not fill the box.
        extent = Math.max(extent, ITEM_SIZE / 2);

        double box = Math.min(boxWidth, STAGE_H) * FILL;
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, box / extent));
    }

    /** Projects a frame to the x/y plane, dropping depth. */
    private static double[] flatten(List<double[]> frame) {
        double[] flat = new double[frame.size() * 2];
        for (int i = 0; i < frame.size(); i++) {
            flat[i * 2] = frame.get(i)[0];
            flat[i * 2 + 1] = frame.get(i)[1];
        }
        return flat;
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
