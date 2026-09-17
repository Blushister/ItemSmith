package com.itemsmith.client.gui;

import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.gui.widget.SmithEditBox;
import com.itemsmith.log.JournalGroup;
import com.itemsmith.network.JournalPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * The catalogue of everything the editor has ever made.
 *
 * <p>One row per thing, not per event: a sword edited five times is one entry here. The row
 * carries only what it takes to recognise an item and decide whether it is the one you are
 * after; everything else -- history, provenance, the moderation actions -- lives on
 * {@link JournalDetailScreen}, one click away.</p>
 *
 * <p>Splitting the two is what lets this list be wide. A side panel would have to steal half
 * the width from the very column staff actually read.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class JournalScreen extends Screen {

    private static final int MAX_W = 420;
    private static final int MAX_H = 300;
    private static final int PAD = 8;
    private static final int HEADER_H = 22;
    private static final int TOOLBAR_H = 22;
    private static final int FOOTER_H = 24;

    /** Tall enough for the item's icon and two lines beside it. */
    private static final int ROW_H = 22;

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault());

    private final List<AbstractWidget> widgets = new ArrayList<>();

    private List<JournalGroup> groups = List.of();
    private String filter = "";
    private String opening = "";
    private int grouping;

    /**
     * Which entries the list is about: everything, edits only, handouts only.
     *
     * <p>Kept apart from the grouping even though they travel together, because they answer
     * different questions -- "what am I looking at" and "how is it stacked up".</p>
     */
    private int scope;

    private int total;
    private int scroll;

    private int gx;
    private int gy;
    private int guiWidth;
    private int guiHeight;
    private int listTop;
    private int listBottom;
    private int listX;
    private int listW;

    public JournalScreen() {
        super(Component.translatable("itemsmith.journal.title"));
    }

    /** Called when a page arrives from the server. */
    public void accept(JournalPayloads.Page page) {
        this.groups = page.groups();
        this.total = page.total();
        this.grouping = page.grouping() & 0xFF;
        this.scope = (page.grouping() >> 8) & 0xFF;
        this.scroll = Math.min(scroll, Math.max(0, groups.size() - 1));

        // A row was clicked and this is the answer: hand the whole thing to the detail screen.
        // Opening only once the history has arrived means that screen never has to render an
        // empty state it would immediately replace.
        if (!opening.isEmpty() && opening.equals(page.selected())) {
            JournalGroup group = find(opening);
            opening = "";
            if (group != null) {
                Minecraft.getInstance().setScreen(
                        new JournalDetailScreen(this, group, page.detail()));
            }
        }
    }

    String filter() {
        return filter;
    }

    int grouping() {
        return JournalPayloads.pack(grouping, scope);
    }

    /** Asks the server for the list again, keeping the current filter and mode. */
    void refresh() {
        PacketDistributor.sendToServer(new JournalPayloads.Query(filter, grouping(), ""));
    }

    private JournalGroup find(String key) {
        for (JournalGroup group : groups) {
            if (group.key().equals(key)) return group;
        }
        return null;
    }

    // -- layout --------------------------------------------------------------

    @Override
    protected void init() {
        widgets.clear();

        guiWidth = Math.min(MAX_W, width - 8);
        guiHeight = Math.min(MAX_H, height - 8);
        gx = (width - guiWidth) / 2;
        gy = (height - guiHeight) / 2;

        listX = gx + PAD;
        listW = guiWidth - PAD * 2;
        listTop = gy + HEADER_H + TOOLBAR_H + 2;
        listBottom = gy + guiHeight - FOOTER_H - 4;

        buildToolbar();

        int buttonW = 78;
        SmithButton close = SmithButton.neutral(
                gx + guiWidth - PAD - buttonW, gy + guiHeight - FOOTER_H + 4, buttonW, 15,
                Component.translatable("itemsmith.ui.cancel"), this::onClose);
        addWidget(close);
        widgets.add(close);
    }

    /** Search on the left, the two ways of grouping on the right. */
    private void buildToolbar() {
        int y = gy + HEADER_H + 4;
        int modeW = 52;
        int scopeW = 46;
        int searchW = listW - modeW * 2 - scopeW * 2 - 12;

        SmithEditBox search = new SmithEditBox(font, listX, y, searchW, Metrics.FIELD,
                Component.literal(""));
        search.setMaxLength(32);
        search.setValue(filter);
        search.setHint(Component.translatable("itemsmith.journal.search")
                .withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
        search.setResponder(text -> {
            filter = text;
            // Queried on each keystroke: the server filters an in-memory list, so the round
            // trip is cheaper than making the staff member press a button.
            scroll = 0;
            refresh();
        });
        addWidget(search);
        widgets.add(search);

        int x = listX + searchW + 4;

        // What is being listed, then how it is grouped. Reading order matches the question.
        scope(x, y, scopeW, 0, "itemsmith.journal.scope.all");
        scope(x + scopeW, y, scopeW, 2, "itemsmith.journal.scope.handouts");

        x += scopeW * 2 + 4;
        mode(x, y, modeW, 0, "itemsmith.journal.by_item");
        mode(x + modeW, y, modeW, 1, "itemsmith.journal.by_type");
    }

    private void scope(int x, int y, int w, int value, String labelKey) {
        boolean active = scope == value;

        SmithButton button = active
                ? SmithButton.accent(x, y, w, Metrics.FIELD, Component.translatable(labelKey),
                        () -> {})
                : SmithButton.neutral(x, y, w, Metrics.FIELD, Component.translatable(labelKey),
                        () -> {
                            scope = value;
                            // Handouts are about people, so that is how they group; edits are
                            // about things. Switching one without the other lands on a view
                            // nobody asked for.
                            grouping = value == 2 ? 2 : 0;
                            scroll = 0;
                            refresh();
                            rebuildWidgets();
                        });
        addWidget(button);
        widgets.add(button);
    }

    private void mode(int x, int y, int w, int value, String labelKey) {
        boolean active = grouping == value;

        SmithButton button = active
                ? SmithButton.accent(x, y, w, Metrics.FIELD, Component.translatable(labelKey), () -> {})
                : SmithButton.neutral(x, y, w, Metrics.FIELD, Component.translatable(labelKey), () -> {
                    grouping = value;
                    scroll = 0;
                    refresh();
                    rebuildWidgets();
                });
        addWidget(button);
        widgets.add(button);
    }

    // -- rendering -----------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);

        g.fill(gx - 1, gy - 1, gx + guiWidth + 1, gy + guiHeight + 1, Theme.SHADOW);
        g.fill(gx, gy, gx + guiWidth, gy + guiHeight, Theme.BG_1);
        Theme.outline(g, gx, gy, guiWidth, guiHeight, Theme.ACCENT_LO);

        JournalChrome.header(g, font, gx, gy, guiWidth, HEADER_H, title.getString(),
                Component.translatable("itemsmith.journal.count", total).getString());

        renderList(g, mouseX, mouseY);

        int footerY = gy + guiHeight - FOOTER_H;
        JournalChrome.footer(g, gx, footerY, guiWidth, FOOTER_H);
        g.drawString(font, translate("itemsmith.journal.hint"), gx + PAD, footerY + 8,
                Theme.TEXT_MUTE, true);

        for (AbstractWidget widget : widgets) {
            widget.render(g, mouseX, mouseY, partialTick);
        }
    }

    /**
     * The rows.
     *
     * <p>Icon, then the name, then the shorthand that settles whether this is the right item:
     * base item, who touched it last, when. The edit count sits on the right because it is the
     * one number that separates a one-off refund from something reworked all week.</p>
     */
    private void renderList(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(listX, listTop, listX + listW, listBottom, Theme.BG_0);
        Theme.outline(g, listX, listTop, listW, listBottom - listTop, Theme.LINE);

        if (groups.isEmpty()) {
            g.drawString(font, translate("itemsmith.journal.empty"), listX + 6, listTop + 7,
                    Theme.TEXT_MUTE, true);
            return;
        }

        g.enableScissor(listX + 1, listTop + 1, listX + listW - 1, listBottom - 1);

        int y = listTop + 2;
        for (int index = scroll; index < groups.size() && y < listBottom; index++) {
            JournalGroup group = groups.get(index);
            boolean hovered = mouseX >= listX && mouseX < listX + listW
                    && mouseY >= y && mouseY < y + ROW_H;

            if (hovered) {
                g.fill(listX + 1, y, listX + listW - 1, y + ROW_H - 1, Theme.accentTint(0x2A));
                g.fill(listX + 1, y, listX + 3, y + ROW_H - 1, Theme.ACCENT);
            } else {
                Theme.stripe(g, listX + 1, y, listW - 2, ROW_H - 1, index);
            }

            var icon = JournalChrome.iconOf(group.itemId());
            if (!icon.isEmpty()) g.renderFakeItem(icon, listX + 6, y + 3);

            int textX = listX + 27;
            String badge = group.revoked()
                    ? translate("itemsmith.journal.badge.revoked")
                    : Component.translatable("itemsmith.journal.badge.edits", group.edits())
                            .getString();
            int badgeW = font.width(badge) + 8;
            int textW = listW - 27 - badgeW - 10;

            g.drawString(font, fit(group.label(), textW), textX, y + 3,
                    group.revoked() ? Theme.TEXT_MUTE : Theme.ACCENT_HI, true);

            String sub = JournalChrome.shortId(group.itemId()) + "  -  " + group.lastAuthor()
                    + "  -  " + STAMP.format(Instant.ofEpochMilli(group.lastTime()));
            g.drawString(font, fit(sub, textW), textX, y + 12, Theme.TEXT_MUTE, true);

            g.drawString(font, badge, listX + listW - 6 - font.width(badge), y + 8,
                    group.revoked() ? Theme.DANGER : Theme.TEXT_DIM, true);

            y += ROW_H;
        }

        g.disableScissor();
    }

    // -- input ---------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (mouseX >= listX && mouseX < listX + listW
                && mouseY >= listTop + 2 && mouseY < listBottom) {
            int row = (int) ((mouseY - (listTop + 2)) / ROW_H) + scroll;
            if (row >= 0 && row < groups.size()) {
                JournalGroup group = groups.get(row);

                opening = group.key();
                PacketDistributor.sendToServer(
                        new JournalPayloads.Query(filter, grouping(), group.key()));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseY >= listTop && mouseY <= listBottom) {
            int visible = Math.max(1, (listBottom - listTop - 4) / ROW_H);
            int max = Math.max(0, groups.size() - visible);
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
        Minecraft.getInstance().setScreen(null);
    }

    private String fit(String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - 6) + "...";
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
