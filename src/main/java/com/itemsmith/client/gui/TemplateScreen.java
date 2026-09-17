package com.itemsmith.client.gui;

import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.client.template.ItemTemplate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * The gallery of ready-made items.
 *
 * <p>Opened over the editor rather than as a tab: picking a starting point is something done
 * once, at the beginning, and a tab would spend a permanent slot on it. Applying one drops
 * straight back into the editor with everything filled in and every control still live.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class TemplateScreen extends Screen {

    private static final int MAX_W = 360;
    private static final int MAX_H = 280;
    private static final int PAD = 8;
    private static final int HEADER_H = 22;
    private static final int FOOTER_H = 24;
    private static final int ROW_H = 24;

    private final EditorScreen parent;
    private final EditorState state;
    private final List<AbstractWidget> widgets = new ArrayList<>();

    private int scroll;

    private int gx;
    private int gy;
    private int guiWidth;
    private int guiHeight;
    private int listTop;
    private int listBottom;

    public TemplateScreen(EditorScreen parent, EditorState state) {
        super(Component.translatable("itemsmith.template.title"));
        this.parent = parent;
        this.state = state;
    }

    @Override
    protected void init() {
        widgets.clear();

        guiWidth = Math.min(MAX_W, width - 8);
        guiHeight = Math.min(MAX_H, height - 8);
        gx = (width - guiWidth) / 2;
        gy = (height - guiHeight) / 2;

        listTop = gy + HEADER_H + 4;
        listBottom = gy + guiHeight - FOOTER_H - 4;

        int buttonW = 78;
        SmithButton back = SmithButton.neutral(
                gx + guiWidth - PAD - buttonW, gy + guiHeight - FOOTER_H + 4, buttonW, 15,
                Component.translatable("itemsmith.journal.back"), this::onClose);
        addWidget(back);
        widgets.add(back);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);

        g.fill(gx - 1, gy - 1, gx + guiWidth + 1, gy + guiHeight + 1, Theme.SHADOW);
        g.fill(gx, gy, gx + guiWidth, gy + guiHeight, Theme.BG_1);
        Theme.outline(g, gx, gy, guiWidth, guiHeight, Theme.ACCENT_LO);

        g.fill(gx + 1, gy + 1, gx + guiWidth - 1, gy + HEADER_H, Theme.BG_3);
        Theme.sunken(g, gx + 1, gy + 1, guiWidth - 2, HEADER_H - 1);
        g.fill(gx + 1, gy + HEADER_H, gx + guiWidth - 1, gy + HEADER_H + 1, Theme.ACCENT);
        g.drawString(font, title.getString(), gx + PAD, gy + 7, Theme.ACCENT_HI, true);

        renderList(g, mouseX, mouseY);

        int footerY = gy + guiHeight - FOOTER_H;
        g.fill(gx + 1, footerY, gx + guiWidth - 1, gy + guiHeight - 1, Theme.BG_0);
        g.fill(gx + 1, footerY, gx + guiWidth - 1, footerY + 1, Theme.ACCENT_LO);
        g.drawString(font, translate("itemsmith.template.hint"), gx + PAD, footerY + 8,
                Theme.TEXT_MUTE, true);

        for (AbstractWidget widget : widgets) {
            widget.render(g, mouseX, mouseY, partialTick);
        }
    }

    private void renderList(GuiGraphics g, int mouseX, int mouseY) {
        int x = gx + PAD;
        int w = guiWidth - PAD * 2;

        g.fill(x, listTop, x + w, listBottom, Theme.BG_0);
        Theme.outline(g, x, listTop, w, listBottom - listTop, Theme.LINE);

        g.enableScissor(x + 1, listTop + 1, x + w - 1, listBottom - 1);

        List<ItemTemplate> templates = ItemTemplate.ALL;
        int y = listTop + 2;

        for (int index = scroll; index < templates.size() && y < listBottom; index++) {
            ItemTemplate template = templates.get(index);
            boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + ROW_H;

            if (hovered) {
                g.fill(x + 1, y, x + w - 1, y + ROW_H - 1, Theme.accentTint(0x2A));
                g.fill(x + 1, y, x + 3, y + ROW_H - 1, Theme.ACCENT);
            } else {
                Theme.stripe(g, x + 1, y, w - 2, ROW_H - 1, index);
            }

            ItemStack icon = JournalChrome.iconOf(template.icon());
            if (!icon.isEmpty()) g.renderFakeItem(icon, x + 6, y + 4);

            g.drawString(font, translate(template.labelKey()), x + 27, y + 4,
                    Theme.ACCENT_HI, true);
            g.drawString(font, fit(translate(template.descriptionKey()), w - 33), x + 27, y + 14,
                    Theme.TEXT_MUTE, true);

            y += ROW_H;
        }

        g.disableScissor();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = gx + PAD;
        int w = guiWidth - PAD * 2;

        if (mouseX >= x && mouseX < x + w && mouseY >= listTop + 2 && mouseY < listBottom) {
            int row = (int) ((mouseY - (listTop + 2)) / ROW_H) + scroll;
            if (row >= 0 && row < ItemTemplate.ALL.size()) {
                // Added to whatever is already there rather than replacing it: a template is a
                // starting point, and someone who opened this after doing work has not asked
                // for that work to be thrown away.
                ItemTemplate.ALL.get(row).apply().accept(state);
                onClose();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseY >= listTop && mouseY <= listBottom) {
            int visible = Math.max(1, (listBottom - listTop - 4) / ROW_H);
            int max = Math.max(0, ItemTemplate.ALL.size() - visible);
            scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
        parent.refreshLayout();
    }

    private String fit(String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - 6) + "...";
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
