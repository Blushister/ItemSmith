package com.itemsmith.client.gui;

import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.gui.widget.SmithEditBox;
import com.itemsmith.library.LibraryEntry;
import com.itemsmith.network.LibraryPayloads;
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
 * The shelf of finished rewards.
 *
 * <p>The third screen, and the one the other two lead to. The editor makes a thing, the
 * journal remembers what happened to it, and this is where the thing waits in between --
 * which is most of the time, because an event is prepared long before it happens.</p>
 *
 * <p>Laid out around the two questions actually asked of it: which reward is this, and who
 * should get it. Everything else is a footnote on a row.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class LibraryScreen extends Screen {

    private static final int MAX_W = 440;
    private static final int MAX_H = 300;
    private static final int PAD = 8;
    private static final int HEADER_H = 22;
    /** Two rows: the filter, then the form that puts the held item on the shelf. */
    private static final int TOOLBAR_H = 40;
    private static final int FOOTER_H = 40;
    private static final int ROW_H = 22;

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("dd/MM/yy").withZone(ZoneId.systemDefault());

    private final List<AbstractWidget> widgets = new ArrayList<>();

    private List<LibraryEntry> entries = List.of();
    private String filter = "";
    private String selected = "";
    private String recipient = "";

    // The form for a new entry. Held on the screen rather than sent field by field: saving is
    // one decision, and three packets for three strings would be three chances to disagree.
    private String newName = "";
    private String newOccasion = "";
    private String newLimit = "";
    private boolean givable;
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

    public LibraryScreen() {
        super(Component.translatable("itemsmith.library.title"));
    }

    public void accept(LibraryPayloads.Page page) {
        this.entries = page.entries();
        this.total = page.total();
        this.scroll = Math.min(scroll, Math.max(0, entries.size() - 1));

        // A row can vanish under the cursor -- somebody else deleting it, an edition running
        // out -- and buttons pointing at nothing are worse than buttons that went grey.
        LibraryEntry chosen = find(selected);
        if (chosen == null) selected = "";
        boolean nowGivable = chosen != null && !chosen.exhausted();
        if (nowGivable != givable) rebuildWidgets();

        // After an action the server answers with the whole shelf, whatever is being searched.
        if (!page.filter().equals(filter)) refresh();
    }

    private LibraryEntry find(String id) {
        for (LibraryEntry entry : entries) {
            if (entry.id().equals(id)) return entry;
        }
        return null;
    }

    private void refresh() {
        PacketDistributor.sendToServer(new LibraryPayloads.Query(filter));
    }

    private void act(LibraryPayloads.Act.Action action, String argument) {
        PacketDistributor.sendToServer(new LibraryPayloads.Act(selected, action, argument));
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
        buildFooter();
    }

    private void buildToolbar() {
        int y = gy + HEADER_H + 4;

        SmithEditBox search = new SmithEditBox(font, listX, y, listW, Metrics.FIELD,
                Component.literal(""));
        search.setMaxLength(32);
        search.setValue(filter);
        search.setHint(Component.translatable("itemsmith.library.search")
                .withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
        search.setResponder(text -> {
            filter = text;
            scroll = 0;
            refresh();
        });
        addWidget(search);
        widgets.add(search);

        // The form for what is in hand: what to call it, what it is for, and how many copies
        // the edition runs to. Blank fields are all valid -- the item's own name, no occasion,
        // an open edition -- so this never stands between someone and saving something.
        int row = y + Metrics.FIELD + 4;
        int saveW = 78;
        int limitW = 40;
        int fieldW = (listW - saveW - limitW - 12) / 2;

        SmithEditBox name = field(listX, row, fieldW, 32, newName,
                "itemsmith.library.name", text -> newName = text);
        SmithEditBox occasion = field(listX + fieldW + 4, row, fieldW, 32, newOccasion,
                "itemsmith.library.occasion", text -> newOccasion = text);

        SmithEditBox limit = field(listX + fieldW * 2 + 8, row, limitW, 4, newLimit,
                "itemsmith.library.limit", text -> newLimit = text);
        limit.setFilter(text -> text.matches("\\d{0,4}"));

        SmithButton save = SmithButton.accent(listX + listW - saveW, row, saveW, Metrics.FIELD,
                Component.translatable("itemsmith.library.save"), this::save);
        addWidget(save);
        widgets.add(save);
    }

    private SmithEditBox field(int x, int y, int w, int max, String value, String hint,
                               java.util.function.Consumer<String> onChange) {
        SmithEditBox box = new SmithEditBox(font, x, y, w, Metrics.FIELD, Component.literal(""));
        box.setMaxLength(max);
        box.setValue(value);
        box.setHint(Component.translatable(hint).withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
        box.setResponder(onChange);
        addWidget(box);
        widgets.add(box);
        return box;
    }

    /** Packs the form into the one argument the payload carries. */
    private void save() {
        PacketDistributor.sendToServer(new LibraryPayloads.Act(
                "", LibraryPayloads.Act.Action.SAVE,
                newName.replace('|', '/') + "|" + newOccasion.replace('|', '/') + "|" + newLimit));

        // Cleared straight away: leaving the last reward's name in the box is how the next one
        // ends up with the wrong label.
        newName = "";
        newOccasion = "";
        newLimit = "";
        rebuildWidgets();
    }

    /** Two rows: who to give it to, then what to do. */
    private void buildFooter() {
        LibraryEntry entry = find(selected);
        boolean chosen = entry != null;
        givable = chosen && !entry.exhausted();

        int y = gy + guiHeight - FOOTER_H + 3;
        int buttonW = Math.min(74, (listW - 12) / 4);

        SmithEditBox who = new SmithEditBox(font, listX, y, listW - buttonW - 4, Metrics.FIELD,
                Component.literal(""));
        who.setMaxLength(16);
        who.setValue(recipient);
        who.setHint(Component.translatable("itemsmith.library.recipient")
                .withStyle(s -> s.withColor(Theme.TEXT_MUTE)));
        who.setEditable(givable);
        addWidget(who);
        widgets.add(who);

        SmithButton give = SmithButton.accent(listX + listW - buttonW, y, buttonW, Metrics.FIELD,
                Component.translatable("itemsmith.library.give"),
                () -> act(LibraryPayloads.Act.Action.GIVE, recipient));
        give.enabled(givable && !recipient.isBlank());
        who.setResponder(text -> {
            recipient = text;
            give.enabled(givable && !text.isBlank());
        });
        addWidget(give);
        widgets.add(give);

        int row = y + Metrics.FIELD + 3;

        SmithButton take = SmithButton.neutral(listX, row, buttonW, 15,
                Component.translatable("itemsmith.library.take"),
                () -> act(LibraryPayloads.Act.Action.TAKE, ""));
        take.enabled(givable);
        addWidget(take);
        widgets.add(take);

        SmithButton delete = SmithButton.danger(listX + buttonW + 4, row, buttonW, 15,
                Component.translatable("itemsmith.library.delete"),
                () -> {
                    act(LibraryPayloads.Act.Action.DELETE, "");
                    selected = "";
                });
        delete.enabled(chosen);
        addWidget(delete);
        widgets.add(delete);

        SmithButton close = SmithButton.neutral(listX + listW - buttonW, row, buttonW, 15,
                Component.translatable("itemsmith.ui.cancel"), this::onClose);
        addWidget(close);
        widgets.add(close);
    }

    // -- rendering -----------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);

        g.fill(gx - 1, gy - 1, gx + guiWidth + 1, gy + guiHeight + 1, Theme.SHADOW);
        g.fill(gx, gy, gx + guiWidth, gy + guiHeight, Theme.BG_1);
        Theme.outline(g, gx, gy, guiWidth, guiHeight, Theme.ACCENT_LO);

        JournalChrome.header(g, font, gx, gy, guiWidth, HEADER_H, title.getString(),
                Component.translatable("itemsmith.library.count", total).getString());

        renderList(g, mouseX, mouseY);

        JournalChrome.footer(g, gx, gy + guiHeight - FOOTER_H, guiWidth, FOOTER_H);

        for (AbstractWidget widget : widgets) {
            widget.render(g, mouseX, mouseY, partialTick);
        }
    }

    /**
     * One row per reward.
     *
     * <p>The id is on every row and never truncated: it is what gets typed into a command,
     * read out over voice chat, and quoted in a log, so it has to survive being read off a
     * screen at a glance.</p>
     */
    private void renderList(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(listX, listTop, listX + listW, listBottom, Theme.BG_0);
        Theme.outline(g, listX, listTop, listW, listBottom - listTop, Theme.LINE);

        if (entries.isEmpty()) {
            g.drawString(font, translate("itemsmith.library.empty"), listX + 6, listTop + 7,
                    Theme.TEXT_MUTE, true);
            return;
        }

        g.enableScissor(listX + 1, listTop + 1, listX + listW - 1, listBottom - 1);

        int y = listTop + 2;
        for (int index = scroll; index < entries.size() && y < listBottom; index++) {
            LibraryEntry entry = entries.get(index);
            boolean chosen = entry.id().equals(selected);
            boolean hovered = mouseX >= listX && mouseX < listX + listW
                    && mouseY >= y && mouseY < y + ROW_H;

            if (chosen) {
                g.fill(listX + 1, y, listX + listW - 1, y + ROW_H - 1, Theme.accentTint(0x55));
                g.fill(listX + 1, y, listX + 3, y + ROW_H - 1, Theme.ACCENT);
            } else if (hovered) {
                g.fill(listX + 1, y, listX + listW - 1, y + ROW_H - 1, Theme.accentTint(0x22));
            } else {
                Theme.stripe(g, listX + 1, y, listW - 2, ROW_H - 1, index);
            }

            ItemStack icon = JournalChrome.iconOf(entry.itemId());
            if (!icon.isEmpty()) g.renderFakeItem(icon, listX + 6, y + 3);

            String edition = entry.limit() > 0
                    ? entry.copies() + "/" + entry.limit()
                    : String.valueOf(entry.copies());
            int badgeW = font.width(edition) + 8;
            int textW = listW - 27 - badgeW - 46;

            g.drawString(font, fit(entry.name(), textW), listX + 27, y + 3,
                    entry.exhausted() ? Theme.TEXT_MUTE : Theme.ACCENT_HI, true);

            String sub = entry.occasion().isEmpty()
                    ? entry.author() + "  -  " + STAMP.format(Instant.ofEpochMilli(entry.created()))
                    : entry.occasion() + "  -  " + entry.author();
            g.drawString(font, fit(sub, textW), listX + 27, y + 12, Theme.TEXT_MUTE, true);

            // The id sits in its own column, monospaced by virtue of the alphabet it uses.
            g.drawString(font, entry.id(), listX + listW - badgeW - 46, y + 8,
                    Theme.TEXT_DIM, true);
            g.drawString(font, edition, listX + listW - 6 - font.width(edition), y + 8,
                    entry.exhausted() ? Theme.DANGER : Theme.GOOD, true);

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
            if (row >= 0 && row < entries.size()) {
                String clicked = entries.get(row).id();
                selected = clicked.equals(selected) ? "" : clicked;
                rebuildWidgets();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseY >= listTop && mouseY <= listBottom) {
            int visible = Math.max(1, (listBottom - listTop - 4) / ROW_H);
            int max = Math.max(0, entries.size() - visible);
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
