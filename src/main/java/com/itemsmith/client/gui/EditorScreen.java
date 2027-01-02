package com.itemsmith.client.gui;

import com.itemsmith.client.gui.tab.ApotheosisTab;
import com.itemsmith.client.gui.tab.AppearanceTab;
import com.itemsmith.client.gui.tab.AbilityTab;
import com.itemsmith.client.gui.tab.AuraTab;
import com.itemsmith.client.gui.tab.ComponentsTab;
import com.itemsmith.client.gui.tab.TooltipTab;
import com.itemsmith.client.gui.tab.RawNbtTab;
import com.itemsmith.client.gui.tab.StatsTab;
import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.client.state.StyleClipboard;
import com.itemsmith.network.ApplyEditPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The editor window.
 *
 * <p>Laid out around the preview: the item you are shaping sits in a band under the tab
 * strip, always visible, with the controls below it. An item editor is judged on whether
 * you can see what you are making, so the preview keeps the prime position.</p>
 *
 * <p>The control area scrolls. At a large GUI scale the usable screen is only a couple of
 * hundred pixels tall, which is less than any honest form for this many fields; scrolling
 * is what keeps the editor usable there instead of silently overlapping itself.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class EditorScreen extends Screen {

    private static final int MAX_W = 520;
    private static final int MAX_H = 330;
    private static final int PAD = 8;
    private static final int HEADER_H = 22;
    private static final int TAB_H = 18;
    private static final int FOOTER_H = 24;
    private static final int SCROLLBAR_W = 3;
    private static final int SCROLL_STEP = 12;

    private final EditorState state;
    private final List<EditorTab> tabs = buildTabs();
    private final List<AbstractWidget> tabWidgets = new ArrayList<>();
    private final List<AbstractWidget> chromeWidgets = new ArrayList<>();
    private final List<TabHit> tabHits = new ArrayList<>();
    private final List<Tip> tips = new ArrayList<>();

    private int activeTab;
    private Component status = Component.empty();
    private int statusColor = Theme.TEXT_DIM;

    private int gx;
    private int gy;
    private int guiWidth;
    private int guiHeight;

    private int previewY;
    private int previewHeight;
    private int previewLoreLines;

    private int contentTop;
    private int contentBottom;
    private int contentScroll;
    private int contentOverflow;

    private record TabHit(int index, int x, int y, int width, int height) {
        boolean hit(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    /**
     * The tab strip for this server.
     *
     * <p>Built rather than declared because one of the tabs only exists when another mod
     * does. A tab that is present but inert is worse than an absent one: it invites a staff
     * member to set a rarity that will never be written.</p>
     */
    private static List<EditorTab> buildTabs() {
        List<EditorTab> built = new ArrayList<>(List.of(
                new AppearanceTab(), new StatsTab(), new ComponentsTab(),
                new AbilityTab(), new AuraTab(), new TooltipTab()));

        if (ApotheosisTab.applies()) built.add(new ApotheosisTab());

        // Last, always: it is the widest privilege and the least often wanted.
        built.add(new RawNbtTab());
        return List.copyOf(built);
    }

    public EditorScreen(EditorState state) {
        super(Component.translatable("itemsmith.ui.title"));
        this.state = state;
    }

    // -- API used by tabs ----------------------------------------------------

    public Font fontRef() {
        return font;
    }

    /**
     * Registers a widget belonging to the active tab.
     *
     * <p>Widgets scrolled entirely out of view are dropped rather than registered: an
     * off-screen widget that still answers clicks is how a scrolling form starts eating
     * input meant for something else. Added with {@code addWidget} so this screen keeps
     * control of when they are drawn -- see {@link #render}.</p>
     */
    public void addTabWidget(AbstractWidget widget) {
        int top = widget.getY();
        int bottom = top + widget.getHeight();
        if (bottom < contentTop || top > contentBottom) return;

        tabWidgets.add(widget);
        addWidget(widget);
    }

    /** The top of the scrolled area, for a part that must not move with it. */
    public int contentTop() {
        return contentTop;
    }

    /** Registers a widget outside the scrolling area -- footer buttons and the like. */
    private void addChromeWidget(AbstractWidget widget) {
        chromeWidgets.add(widget);
        addWidget(widget);
    }

    /**
     * Attaches an explanation to a rectangle, shown while the pointer rests on it.
     *
     * <p>Drawn by this screen rather than through vanilla's deferred tooltip: the editor
     * never calls {@code super.render}, so the vanilla mechanism would register a tooltip
     * that nothing ever paints.</p>
     */
    public void addTip(int x, int y, int width, int height, String text) {
        if (text == null || text.isEmpty()) return;
        tips.add(new Tip(x, y, width, height, List.of(text)));
    }

    /**
     * Attaches several lines to a rectangle.
     *
     * <p>For the explanations that are a list rather than a sentence -- what a gem does to
     * each kind of item, say. Given as lines rather than one string with breaks in it because
     * the source of them is usually already a list, and re-splitting text is how a line that
     * happens to contain a break ends up in two places.</p>
     */
    public void addTip(int x, int y, int width, int height, List<String> lines) {
        if (lines == null || lines.isEmpty()) return;
        tips.add(new Tip(x, y, width, height, List.copyOf(lines)));
    }

    private record Tip(int x, int y, int width, int height, List<String> lines) {
        boolean hit(int mx, int my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    /**
     * Rebuilds after a structural change -- a lore line added, removed or moved.
     *
     * <p>Typing never comes through here: the edit boxes write straight into
     * {@link EditorState} through their responders and the preview reads that state every
     * frame. Rebuilding on each keystroke would drop focus mid-word.</p>
     */
    /**
     * The item as the current edit would leave it, for the header.
     *
     * <p>Rebuilt on each layout pass rather than each frame: {@code toStack()} parses raw
     * NBT and rewrites several components, which is fine sixty times a second on a beefy
     * machine and not fine on the one an event host is streaming from.</p>
     */
    private ItemStack previewStack = ItemStack.EMPTY;

    private int age;
    private boolean restoring;

    /** Typing does not rebuild the screen, so the item on show is refreshed on its own. */
    @Override
    public void tick() {
        if (++age % 5 == 0) previewStack = state.toStack();
    }

    /**
     * Rebuilds the screen. A search box rebuilds it on every letter, so whichever field was
     * being typed in gets the keyboard back.
     */
    public void refreshLayout() {
        // Moving the cursor below tells the field its text changed, which asks for a rebuild.
        if (restoring) return;

        previewStack = state.toStack();
        EditBox typing = getFocused() instanceof EditBox box ? box : null;
        rebuildWidgets();
        if (typing == null) return;

        for (AbstractWidget widget : tabWidgets) {
            if (widget instanceof EditBox box && box.getX() == typing.getX() && box.getY() == typing.getY()) {
                setFocused(box);
                restoring = true;
                box.moveCursorTo(typing.getCursorPosition(), false);
                restoring = false;
                return;
            }
        }
    }

    /** Shows the server's verdict. A refusal keeps the screen open so the work is not lost. */
    public void showResult(boolean success, Component message) {
        if (success) {
            onClose();
            return;
        }
        this.status = message;
        this.statusColor = Theme.DANGER;
    }

    // -- layout --------------------------------------------------------------

    @Override
    protected void init() {
        // Built here as well as on refresh: the header is drawn from the first frame, and an
        // empty stack in it would read as the item having vanished.
        previewStack = state.toStack();
        tabWidgets.clear();
        chromeWidgets.clear();
        tabHits.clear();
        tips.clear();

        guiWidth = Math.min(MAX_W, width - 8);
        guiHeight = Math.min(MAX_H, height - 8);
        gx = (width - guiWidth) / 2;
        gy = (height - guiHeight) / 2;

        int innerX = gx + PAD;
        int innerW = guiWidth - PAD * 2;

        layoutTabStrip(innerX, gy + HEADER_H, innerW);

        int footerY = gy + guiHeight - FOOTER_H;
        int afterTabs = gy + HEADER_H + TAB_H + 4;

        // The preview shrinks before the controls do: one lore line still tells you the
        // colour and the font, which is what the preview is for.
        int roomForPreview = footerY - afterTabs - 60;
        previewLoreLines = roomForPreview >= TooltipPreview.heightFor(state, 3) ? 3
                : roomForPreview >= TooltipPreview.heightFor(state, 1) ? 1 : 0;
        EditorTab tab = tabs.get(activeTab);
        // With the item in the middle there is nothing left for a strip above to show.
        boolean columned = tab.center() != EditorTab.Center.NONE;
        // These tabs keep the scrollbar's room whether it shows or not: their height and their
        // layout must be worked out on the same width, or the last row of skins gets cut off.
        int usable = columned ? innerW - SCROLLBAR_W - 3 : innerW;
        boolean centered = columned && Columns.wide(usable);
        previewHeight = centered ? 0 : TooltipPreview.heightFor(state, previewLoreLines);
        previewY = afterTabs;

        contentTop = centered ? afterTabs + 5 : previewY + previewHeight + 6;
        contentBottom = footerY - 3;

        int visibleHeight = Math.max(0, contentBottom - contentTop);
        int required = tab.requiredHeight(state, usable);
        contentOverflow = Math.max(0, required - visibleHeight);
        contentScroll = Mth.clamp(contentScroll, 0, contentOverflow);

        int contentWidth = columned || contentOverflow == 0 ? usable : innerW - SCROLLBAR_W - 3;
        tab.layout(this, state, innerX, contentTop - contentScroll, contentWidth, required);

        int buttonW = Math.min(74, (innerW - 16) / 5);
        int buttonY = footerY + (FOOTER_H - 15) / 2;
        // Applying an unparsable raw tag would silently drop data, so the button is closed
        // off entirely rather than letting the server refuse the packet later.
        addChromeWidget(SmithButton.accent(
                gx + guiWidth - PAD - buttonW, buttonY, buttonW, 15,
                Component.translatable("itemsmith.ui.apply"), this::apply));
        addChromeWidget(SmithButton.neutral(
                gx + guiWidth - PAD - buttonW * 2 - 4, buttonY, buttonW, 15,
                Component.translatable("itemsmith.ui.cancel"), this::onClose));

        // On the far left, away from Apply: opening a gallery and applying an edit are not
        // neighbouring intentions, and the two buttons should not be neighbours either.
        addChromeWidget(SmithButton.neutral(gx + PAD, buttonY, buttonW, 15,
                Component.translatable("itemsmith.template.button"),
                () -> Minecraft.getInstance().setScreen(new TemplateScreen(this, state))));

        addChromeWidget(SmithButton.neutral(gx + PAD + buttonW + 4, buttonY, buttonW, 15,
                Component.translatable("itemsmith.style.copy"), () -> {
                    StyleClipboard.copy(state);
                    status = Component.translatable("itemsmith.style.copied");
                    statusColor = Theme.TEXT_DIM;
                    refreshLayout();
                }));
        addChromeWidget(SmithButton.neutral(gx + PAD + (buttonW + 4) * 2, buttonY, buttonW, 15,
                Component.translatable("itemsmith.style.paste"), () -> {
                    StyleClipboard.paste(state);
                    status = Component.translatable("itemsmith.style.pasted");
                    statusColor = Theme.TEXT_DIM;
                    refreshLayout();
                }).enabled(!StyleClipboard.isEmpty()));
    }

    /**
     * Places the tab strip, shrinking it rather than letting it run off the panel.
     *
     * <p>Tabs are drawn rectangles tested in {@link #mouseClicked} rather than widgets, so
     * the strip stays one continuous band. Five tabs at a large GUI scale overflow a narrow
     * panel, so the padding is squeezed first and the labels truncated only if that is still
     * not enough -- a clipped tab is one nobody can click.</p>
     */
    private void layoutTabStrip(int x, int y, int available) {
        int gaps = 2 * (tabs.size() - 1);
        int labelTotal = 0;
        for (EditorTab tab : tabs) {
            labelTotal += font.width(Component.translatable(tab.labelKey()).getString());
        }

        int padding = Math.max(4, Math.min(20, (available - gaps - labelTotal) / tabs.size()));
        int budget = available - gaps - padding * tabs.size();
        boolean truncate = budget < labelTotal;

        int total = gaps;
        for (EditorTab tab : tabs) {
            String label = Component.translatable(tab.labelKey()).getString();
            if (truncate) label = font.plainSubstrByWidth(label, Math.max(8, budget / tabs.size()));
            total += font.width(label) + padding;
        }

        int cursor = x + Math.max(0, (available - total) / 2);
        for (int i = 0; i < tabs.size(); i++) {
            String label = Component.translatable(tabs.get(i).labelKey()).getString();
            if (truncate) {
                int share = Math.max(8, budget / tabs.size());
                label = font.plainSubstrByWidth(label, share);
            }
            int width = font.width(label) + padding;
            tabHits.add(new TabHit(i, cursor, y, width, TAB_H));
            cursor += width + 2;
        }
    }

    /** Label as drawn in the strip, already truncated to the tab's own width. */
    private String tabLabel(TabHit tab) {
        String full = Component.translatable(tabs.get(tab.index()).labelKey()).getString();
        return font.width(full) <= tab.width() - 4
                ? full
                : font.plainSubstrByWidth(full, tab.width() - 4);
    }

    // -- rendering -----------------------------------------------------------

    /**
     * Draws the whole screen, without ever calling {@code super.render}.
     *
     * <p>That omission is the point. {@code Screen.render} calls {@link #renderBackground},
     * whose blur is a post-process over the framebuffer -- and {@code enableScissor} flushes
     * buffered GUI geometry into that framebuffer. Letting the background run a second time
     * at the end therefore blurs everything already drawn, leaving only the widgets painted
     * afterwards sharp. So the background runs exactly once, first, and every widget is
     * drawn here explicitly.</p>
     */
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);

        // Window frame: a dark outer edge, then the copper rule. One border alone leaves the
        // panel sitting flat against the blurred world behind it.
        g.fill(gx - 1, gy - 1, gx + guiWidth + 1, gy + guiHeight + 1, Theme.SHADOW);
        g.fill(gx, gy, gx + guiWidth, gy + guiHeight, Theme.BG_1);
        Theme.outline(g, gx, gy, guiWidth, guiHeight, Theme.ACCENT_LO);

        renderHeader(g);
        renderTabStrip(g, mouseX, mouseY);

        if (previewHeight > 0) {
            TooltipPreview.render(g, font, state, gx + PAD, previewY,
                    guiWidth - PAD * 2, previewHeight, previewLoreLines);
        }

        // Everything scrollable is clipped: a half-scrolled row must not spill over the
        // preview above it or the footer below.
        g.enableScissor(gx + 1, contentTop, gx + guiWidth - 1, contentBottom);
        tabs.get(activeTab).renderContent(g, font, state, mouseX, mouseY);
        for (AbstractWidget widget : tabWidgets) {
            widget.render(g, mouseX, mouseY, partialTick);
        }
        g.disableScissor();

        // Outside the scrolled area: the item stays put while the columns move.
        if (previewHeight == 0 && tabs.get(activeTab).center() == EditorTab.Center.ITEM) {
            Columns columns = Columns.of(gx + PAD, guiWidth - PAD * 2 - SCROLLBAR_W - 3, 50);
            ItemStage.render(g, font, previewStack, columns.centerX(), contentTop - 5,
                    columns.centerWidth(), contentBottom - contentTop + 5);
        }

        renderScrollbar(g);
        renderFooter(g);

        for (AbstractWidget widget : chromeWidgets) {
            widget.render(g, mouseX, mouseY, partialTick);
        }

        renderStatus(g);
        renderTip(g, mouseX, mouseY);
    }

    /** A line across the foot of the content: the footer itself is full of buttons. */
    private void renderStatus(GuiGraphics g) {
        if (status.getString().isEmpty()) return;

        int y = gy + guiHeight - FOOTER_H - 11;
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 300.0F);
        g.fill(gx + 1, y, gx + guiWidth - 1, y + 11, Theme.BG_0);
        g.drawString(font, status.getString(), gx + PAD, y + 2, statusColor, true);
        g.pose().popPose();
    }

    /** The explanation for whatever the pointer is resting on, drawn above everything. */
    private void renderTip(GuiGraphics g, int mouseX, int mouseY) {
        if (mouseY < contentTop || mouseY > contentBottom) return;

        for (Tip tip : tips) {
            if (!tip.hit(mouseX, mouseY)) continue;

            drawTip(g, tip, mouseX, mouseY);
            return;
        }
    }

    /** Space a tip may take before its text is wrapped into the next line. */
    private static final int TIP_MAX_W = 200;
    private static final int TIP_LINE_H = 10;

    /**
     * Draws one tip, wrapped.
     *
     * <p>It used to size its box to the text and then clamp that box to the window, while
     * drawing the text whole -- so any tip longer than the editor ran out past its own border
     * and over whatever was behind it. Wrapping first means the box is always the size of what
     * is in it.</p>
     */
    private void drawTip(GuiGraphics g, Tip tip, int mouseX, int mouseY) {
        // Lifted clear of everything else first. A tip is drawn last but at the same depth as
        // the rows underneath it, and at the same depth the text drawn earlier wins the pixel
        // -- so a long tip came out with the list showing straight through it. Vanilla lifts
        // its own tooltips by 400 for exactly this reason.
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 400.0F);

        drawTipAt(g, tip, mouseX, mouseY);

        g.pose().popPose();
    }

    private void drawTipAt(GuiGraphics g, Tip tip, int mouseX, int mouseY) {
        int limit = Math.min(TIP_MAX_W, guiWidth - 24);

        List<net.minecraft.util.FormattedCharSequence> wrapped = new ArrayList<>();
        for (String line : tip.lines()) {
            wrapped.addAll(font.split(net.minecraft.network.chat.Component.literal(line), limit));
        }
        if (wrapped.isEmpty()) return;

        int width = 0;
        for (net.minecraft.util.FormattedCharSequence line : wrapped) {
            width = Math.max(width, font.width(line));
        }
        width += 8;

        int height = wrapped.size() * TIP_LINE_H + 5;

        // Flipped to the left near the right edge, and lifted clear of the pointer near the
        // bottom, so a tip never falls outside the window that owns it.
        int x = mouseX + 10 + width > gx + guiWidth ? mouseX - width - 6 : mouseX + 10;
        int y = mouseY + 6 + height > gy + guiHeight ? mouseY - height - 4 : mouseY + 6;

        g.fill(x, y, x + width, y + height, Theme.BG_0);
        Theme.outline(g, x, y, width, height, Theme.ACCENT_LO);

        for (int i = 0; i < wrapped.size(); i++) {
            // The first line is the point; the rest is detail, and reads better held back.
            int colour = i == 0 ? Theme.TEXT : Theme.TEXT_DIM;
            g.drawString(font, wrapped.get(i), x + 4, y + 3 + i * TIP_LINE_H, colour, true);
        }
    }

    private void renderHeader(GuiGraphics g) {
        g.fill(gx + 1, gy + 1, gx + guiWidth - 1, gy + HEADER_H, Theme.BG_3);
        Theme.sunken(g, gx + 1, gy + 1, guiWidth - 2, HEADER_H - 1);

        // A copper rule closes the title bar. Without it the header is just a slightly paler
        // band, and the window has no top edge to read.
        g.fill(gx + 1, gy + HEADER_H, gx + guiWidth - 1, gy + HEADER_H + 1, Theme.ACCENT);

        // The item itself, at the top left. It is the subject of the whole window.
        g.renderItem(previewStack, gx + PAD, gy + 3);

        g.drawString(font, title.getString(), gx + PAD + 20, gy + 7, Theme.ACCENT_HI, true);

        // The item id removes any doubt about what is being edited: two similarly renamed
        // items are otherwise indistinguishable in the preview.
        String itemId = BuiltInRegistries.ITEM.getKey(state.original().getItem()).toString();
        int idWidth = font.width(itemId);
        if (idWidth < guiWidth - PAD * 2 - font.width(title.getString()) - 10) {
            g.drawString(font, itemId, gx + guiWidth - PAD - idWidth, gy + 7, Theme.TEXT_MUTE, true);
        }
    }

    private void renderTabStrip(GuiGraphics g, int mouseX, int mouseY) {
        // The strip sits on the recessed background; the active tab is cut out of it and
        // joined to the content below, which is what tells you which page you are on without
        // having to read the labels.
        g.fill(gx + 1, gy + HEADER_H + 1, gx + guiWidth - 1, gy + HEADER_H + 1 + TAB_H, Theme.BG_0);

        for (TabHit tab : tabHits) {
            boolean active = tab.index() == activeTab;
            boolean hovered = tab.hit(mouseX, mouseY);

            int left = tab.x();
            int top = tab.y() + 2;
            int width = tab.width();
            int height = tab.height() - 3;

            g.fill(left, top, left + width, top + height,
                    active ? Theme.ACCENT : hovered ? Theme.BG_3 : Theme.BG_2);
            Theme.raised(g, left, top, width, height);
            Theme.outline(g, left, top, width, height, active ? Theme.ACCENT_HI : Theme.ACCENT_LO);

            String label = tabLabel(tab);
            g.drawString(font, label, left + (width - font.width(label)) / 2, top + 4,
                    active ? Theme.BG_0 : Theme.TEXT, !active);
        }
    }

    private void renderScrollbar(GuiGraphics g) {
        if (contentOverflow <= 0) return;

        int trackX = gx + guiWidth - PAD - SCROLLBAR_W;
        int trackHeight = contentBottom - contentTop;
        g.fill(trackX, contentTop, trackX + SCROLLBAR_W, contentBottom, Theme.BG_0);

        Theme.sunken(g, trackX, contentTop, SCROLLBAR_W, trackHeight);

        int thumbHeight = Math.max(12, trackHeight * trackHeight / (trackHeight + contentOverflow));
        int thumbY = contentTop
                + (trackHeight - thumbHeight) * contentScroll / Math.max(1, contentOverflow);

        g.fill(trackX, thumbY, trackX + SCROLLBAR_W, thumbY + thumbHeight, Theme.ACCENT);
        Theme.raised(g, trackX, thumbY, SCROLLBAR_W, thumbHeight);
    }

    private void renderFooter(GuiGraphics g) {
        int footerY = gy + guiHeight - FOOTER_H;

        // The action bar gets its own recessed band. A divider alone leaves Apply and Cancel
        // floating in the same space as the form, which is exactly where they must not read.
        g.fill(gx + 1, footerY, gx + guiWidth - 1, gy + guiHeight - 1, Theme.BG_0);
        g.fill(gx + 1, footerY, gx + guiWidth - 1, footerY + 1, Theme.ACCENT_LO);

    }

    // -- input ---------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (TabHit tab : tabHits) {
            if (tab.hit(mouseX, mouseY)) {
                if (tab.index() != activeTab) {
                    activeTab = tab.index();
                    contentScroll = 0;
                    rebuildWidgets();
                }
                return true;
            }
        }
        // A row scrolled half out of view still lies under the footer: there, only the
        // footer's own buttons answer.
        if (mouseY < contentTop || mouseY > contentBottom) {
            for (AbstractWidget widget : chromeWidgets) {
                if (widget.mouseClicked(mouseX, mouseY, button)) return true;
            }
            return false;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) return true;

        // Last refusal: a gesture the widgets did not claim may still belong to the tab.
        return tabs.get(activeTab).tabMouseClicked(this, state, mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button,
                                double dragX, double dragY) {
        if (tabs.get(activeTab).tabMouseDragged(this, state, mouseX, mouseY, button)) return true;
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (tabs.get(activeTab).tabMouseReleased(this, state, mouseX, mouseY, button)) return true;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (contentOverflow > 0 && mouseY >= contentTop && mouseY <= contentBottom) {
            int next = Mth.clamp(contentScroll - (int) Math.round(scrollY * SCROLL_STEP),
                    0, contentOverflow);
            if (next != contentScroll) {
                contentScroll = next;
                rebuildWidgets();
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void apply() {
        // The raw tag may have been broken since the button was drawn.
        if (!state.customDataValid()) {
            status = Component.literal(String.valueOf(state.customDataError()));
            statusColor = Theme.DANGER;
            return;
        }
        PacketDistributor.sendToServer(new ApplyEditPayload(state.sessionId(), state.toStack()));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
