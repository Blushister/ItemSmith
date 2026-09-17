package com.itemsmith.client.gui;

import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.log.EditRecord;
import com.itemsmith.log.JournalGroup;
import com.itemsmith.network.JournalPayloads;
import com.itemsmith.network.ModerationPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * One item's file: what it is, where it came from, and what can be done about it.
 *
 * <p>Its own screen rather than a panel beside the list. A refund argument or an event
 * post-mortem is read here, and reading it means following a history down the page -- which
 * needs the whole width, not the half a split view could spare.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class JournalDetailScreen extends Screen {

    private static final int MAX_W = 420;
    private static final int MAX_H = 300;
    private static final int PAD = 8;
    private static final int HEADER_H = 22;
    private static final int IDENTITY_H = 26;
    private static final int FOOTER_H = 24;
    private static final int ROW_H = 11;

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());

    private final JournalScreen parent;
    private final List<AbstractWidget> widgets = new ArrayList<>();

    private JournalGroup group;
    private List<EditRecord> history;
    private int scroll;

    private int gx;
    private int gy;
    private int guiWidth;
    private int guiHeight;
    private int factsTop;
    private int historyTop;
    private int historyBottom;

    public JournalDetailScreen(JournalScreen parent, JournalGroup group, List<EditRecord> history) {
        super(Component.translatable("itemsmith.journal.detail"));
        this.parent = parent;
        this.group = group;
        this.history = history;
    }

    /**
     * A fresh page after an action.
     *
     * <p>Revoking changes what this screen says about itself, so the answer is folded back in
     * rather than left showing a state the server no longer agrees with. A row that has
     * vanished sends the reader back to the list, which is the only honest thing to show.</p>
     */
    public void accept(JournalPayloads.Page page) {
        for (JournalGroup candidate : page.groups()) {
            if (candidate.key().equals(group.key())) {
                this.group = candidate;
                if (!page.detail().isEmpty()) this.history = page.detail();
                rebuildWidgets();
                return;
            }
        }
        back();
    }

    // -- layout --------------------------------------------------------------

    @Override
    protected void init() {
        widgets.clear();

        guiWidth = Math.min(MAX_W, width - 8);
        guiHeight = Math.min(MAX_H, height - 8);
        gx = (width - guiWidth) / 2;
        gy = (height - guiHeight) / 2;

        factsTop = gy + HEADER_H + IDENTITY_H + 4;
        historyTop = factsTop + 12 * 3 + 10;
        historyBottom = gy + guiHeight - FOOTER_H - 4;

        int innerX = gx + PAD;
        int innerW = guiWidth - PAD * 2;
        int y = gy + guiHeight - FOOTER_H + 4;
        int buttonW = Math.min(78, (innerW - 12) / 4);

        // Locating and revoking need something to match on; the server leaves that empty for a
        // row that stands for a whole item type rather than one item.
        boolean actionable = !group.target().isEmpty();

        action(innerX, y, buttonW, "itemsmith.journal.locate", actionable,
                ModerationPayload.Action.LOCATE);
        action(innerX + buttonW + 4, y, buttonW, "itemsmith.journal.copy", group.snapshot(),
                ModerationPayload.Action.COPY);

        SmithButton revoke = group.revoked()
                ? SmithButton.neutral(innerX + (buttonW + 4) * 2, y, buttonW, 15,
                        Component.translatable("itemsmith.journal.restore"),
                        () -> send(ModerationPayload.Action.RESTORE))
                : SmithButton.danger(innerX + (buttonW + 4) * 2, y, buttonW, 15,
                        Component.translatable("itemsmith.journal.revoke"),
                        () -> send(ModerationPayload.Action.REVOKE));
        revoke.enabled(actionable);
        addWidget(revoke);
        widgets.add(revoke);

        SmithButton back = SmithButton.neutral(
                gx + guiWidth - PAD - buttonW, y, buttonW, 15,
                Component.translatable("itemsmith.journal.back"), this::back);
        addWidget(back);
        widgets.add(back);
    }

    private void action(int x, int y, int width, String labelKey, boolean enabled,
                        ModerationPayload.Action action) {
        SmithButton button = SmithButton.neutral(x, y, width, 15,
                Component.translatable(labelKey), () -> send(action));
        button.enabled(enabled);
        addWidget(button);
        widgets.add(button);
    }

    private void send(ModerationPayload.Action action) {
        PacketDistributor.sendToServer(
                new ModerationPayload(group.target(), group.latestEdit(), action));

        // Ask for this row again: the answer is what tells the screen whether it worked. The
        // list's own filter is reused, so the row comes back in the same page it came from
        // rather than being pushed out of an unfiltered one.
        PacketDistributor.sendToServer(
                new JournalPayloads.Query(parent.filter(), parent.grouping(), group.key()));
    }

    private void back() {
        parent.refresh();
        Minecraft.getInstance().setScreen(parent);
    }

    // -- rendering -----------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);

        g.fill(gx - 1, gy - 1, gx + guiWidth + 1, gy + guiHeight + 1, Theme.SHADOW);
        g.fill(gx, gy, gx + guiWidth, gy + guiHeight, Theme.BG_1);
        Theme.outline(g, gx, gy, guiWidth, guiHeight, Theme.ACCENT_LO);

        JournalChrome.header(g, font, gx, gy, guiWidth, HEADER_H, title.getString(),
                group.revoked() ? translate("itemsmith.journal.state.revoked") : "");

        renderIdentity(g);
        renderFacts(g);
        renderHistory(g);

        JournalChrome.footer(g, gx, gy + guiHeight - FOOTER_H, guiWidth, FOOTER_H);

        for (AbstractWidget widget : widgets) {
            widget.render(g, mouseX, mouseY, partialTick);
        }
    }

    /** Icon, name, registry id: what the item is, before anything about its paperwork. */
    private void renderIdentity(GuiGraphics g) {
        int x = gx + PAD;
        int y = gy + HEADER_H + 4;

        ItemStack icon = JournalChrome.iconOf(group.itemId());
        int textX = x;

        if (!icon.isEmpty()) {
            g.fill(x, y, x + 20, y + 20, Theme.SLOT_BG);
            Theme.sunken(g, x, y, 20, 20);
            g.renderFakeItem(icon, x + 2, y + 2);
            textX = x + 26;
        }

        g.drawString(font, fit(group.label(), guiWidth - PAD * 2 - 26), textX, y + 2,
                group.revoked() ? Theme.TEXT_MUTE : Theme.ACCENT_HI, true);
        g.drawString(font, fit(group.itemId(), guiWidth - PAD * 2 - 26), textX, y + 12,
                Theme.TEXT_MUTE, true);
    }

    /** The paperwork, in two columns so it does not push the history off the screen. */
    private void renderFacts(GuiGraphics g) {
        int x = gx + PAD;
        int w = guiWidth - PAD * 2;
        int half = w / 2;

        Theme.dividerH(g, x, factsTop - 4, w);

        int y = factsTop;
        fact(g, x, y, "itemsmith.journal.field.edits", String.valueOf(group.edits()), Theme.TEXT);
        fact(g, x + half, y, "itemsmith.journal.field.state",
                translate(group.revoked()
                        ? "itemsmith.journal.state.revoked" : "itemsmith.journal.state.live"),
                group.revoked() ? Theme.DANGER : Theme.GOOD);

        y += 12;
        fact(g, x, y, "itemsmith.journal.field.last", group.lastAuthor(), Theme.TEXT);
        fact(g, x + half, y, "itemsmith.journal.field.snapshot",
                translate(group.snapshot() ? "itemsmith.journal.yes" : "itemsmith.journal.no"),
                group.snapshot() ? Theme.GOOD : Theme.TEXT_MUTE);

        y += 12;
        fact(g, x, y, "itemsmith.journal.field.when",
                STAMP.format(Instant.ofEpochMilli(group.lastTime())), Theme.TEXT);
        if (!group.target().isEmpty()) {
            fact(g, x + half, y, "itemsmith.journal.field.id", shortKey(group.target()),
                    Theme.TEXT_MUTE);
        }
    }

    private void fact(GuiGraphics g, int x, int y, String labelKey, String value, int color) {
        g.drawString(font, translate(labelKey), x, y, Theme.TEXT_MUTE, true);
        g.drawString(font, fit(value, guiWidth / 2 - PAD - 60), x + 58, y, color, true);
    }

    /** Every pass the item has had, newest first. */
    private void renderHistory(GuiGraphics g) {
        int x = gx + PAD;
        int w = guiWidth - PAD * 2;

        Theme.section(g, font, translate("itemsmith.journal.history"), x, historyTop - 12, w);

        g.fill(x, historyTop, x + w, historyBottom, Theme.BG_0);
        Theme.outline(g, x, historyTop, w, historyBottom - historyTop, Theme.LINE);

        if (history.isEmpty()) {
            g.drawString(font, translate("itemsmith.journal.empty"), x + 6, historyTop + 5,
                    Theme.TEXT_MUTE, true);
            return;
        }

        g.enableScissor(x + 1, historyTop + 1, x + w - 1, historyBottom - 1);

        int y = historyTop + 3;
        for (int index = scroll; index < history.size() && y < historyBottom; index++) {
            EditRecord record = history.get(index);
            Theme.stripe(g, x + 1, y - 1, w - 2, ROW_H, index);

            g.drawString(font, STAMP.format(Instant.ofEpochMilli(record.timestamp())),
                    x + 5, y, Theme.TEXT_MUTE, true);
            g.drawString(font, fit(record.author(), 90), x + 92, y, Theme.TEXT_DIM, true);

            // The name at the time of that pass: a rename is the change staff most often want
            // to see, and the only one a one-line history has room to show.
            // For a handout, who received it; for an edit, the name it had at the time. Both
            // answer the question the row is being read for, and it is not the same question.
            boolean handout = record.kind() == com.itemsmith.log.EditRecord.Kind.HANDOUT;
            String name = handout
                    ? "-> " + record.subject()
                    : record.itemName().isEmpty()
                            ? JournalChrome.shortId(record.itemId()) : record.itemName();
            g.drawString(font, fit(name, w - 190), x + 186, y,
                    handout ? Theme.GOOD : Theme.TEXT, true);

            y += ROW_H;
        }

        g.disableScissor();
    }

    // -- input ---------------------------------------------------------------

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseY >= historyTop && mouseY <= historyBottom) {
            int visible = Math.max(1, (historyBottom - historyTop - 6) / ROW_H);
            int max = Math.max(0, history.size() - visible);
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
        back();
    }

    private String fit(String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - 6) + "...";
    }

    /** A UUID is unreadable in full and unambiguous in eight characters. */
    private static String shortKey(String key) {
        return key.length() <= 8 ? key : key.substring(0, 8);
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
