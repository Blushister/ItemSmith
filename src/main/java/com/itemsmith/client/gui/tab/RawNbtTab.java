package com.itemsmith.client.gui.tab;

import com.itemsmith.client.gui.EditorScreen;
import com.itemsmith.client.gui.EditorTab;
import com.itemsmith.client.gui.Metrics;
import com.itemsmith.client.gui.Theme;
import com.itemsmith.client.gui.widget.SmithButton;
import com.itemsmith.client.gui.widget.SmithEditBox;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.permission.PermissionNodes;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * Raw {@code minecraft:custom_data} as SNBT.
 *
 * <p>The escape hatch for everything the other tabs do not model. Parsed on every keystroke
 * so a mistake is visible immediately rather than at apply time, and the apply is blocked
 * while the text is invalid -- writing an unparsable tag would silently drop data.</p>
 *
 * <p>Minecraft has no multi-line text widget, so the tag is edited as a list of single-line
 * fields joined by newlines. Ugly, but it beats one 300-character line you cannot read.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class RawNbtTab implements EditorTab {

    private static final int FIELD_H = Metrics.FIELD;
    private static final int ROW_H = Metrics.ROW;
    private static final int CAPTION_H = Metrics.CAPTION;
    private static final int MIN_ROWS = 8;

    private List<String> lines = new ArrayList<>();
    private boolean loaded;

    private int originX;
    private int contentWidth;
    private int captionY;
    private int errorY;
    private int helpY;

    @Override
    public String labelKey() {
        return "itemsmith.ui.tab.nbt";
    }

    @Override
    public String requiredNode() {
        return PermissionNodes.NBT;
    }

    @Override
    public int requiredHeight(EditorState state, int width) {
        int rows = Math.max(MIN_ROWS, lines.size() + 1);
        return CAPTION_H + rows * ROW_H + FIELD_H + 6 + CAPTION_H;
    }

    @Override
    public void layout(EditorScreen screen, EditorState state, int x, int y, int width, int height) {
        boolean editable = state.may(PermissionNodes.NBT);

        if (!loaded) {
            lines = split(state.customDataSnbt());
            loaded = true;
        }

        originX = x;
        contentWidth = width;

        int cursorY = y;
        captionY = cursorY;
        cursorY += CAPTION_H;

        int rows = Math.max(MIN_ROWS, lines.size());
        while (lines.size() < rows) lines.add("");

        for (int index = 0; index < rows; index++) {
            int position = index;
            SmithEditBox box = new SmithEditBox(screen.fontRef(), x + 2, cursorY,
                    width - 4, FIELD_H, Component.literal(""));
            box.setMaxLength(32767);
            box.setValue(lines.get(index));
            box.setEditable(editable);
            box.setResponder(value -> {
                lines.set(position, value);
                state.customDataSnbt(join(lines));
            });
            screen.addTabWidget(box);
            cursorY += ROW_H;
        }

        screen.addTabWidget(SmithButton.neutral(x + 2, cursorY, width - 4, FIELD_H,
                Component.translatable("itemsmith.ui.nbt.add_line"), () -> {
                    lines.add("");
                    screen.refreshLayout();
                }).enabled(editable));
        cursorY += FIELD_H + 6;

        errorY = cursorY;
        helpY = cursorY + CAPTION_H;
    }

    @Override
    public void renderContent(GuiGraphics g, Font font, EditorState state, int mouseX, int mouseY) {
        Theme.section(g, font, translate("itemsmith.ui.section.custom_data"),
                originX + 2, captionY, contentWidth - 4);

        if (state.customDataValid()) {
            g.drawString(font, translate("itemsmith.ui.nbt.valid"),
                    originX + 4, errorY, Theme.GOOD, true);
        } else {
            String message = state.customDataError();
            if (message == null) message = "";
            if (message.length() > 60) message = message.substring(0, 60) + "...";
            g.drawString(font, message, originX + 4, errorY, Theme.DANGER, true);
        }

        g.drawString(font, translate("itemsmith.ui.nbt.help"),
                originX + 4, helpY, Theme.TEXT_MUTE, true);
    }

    /**
     * Breaks a tag into one row per top-level entry.
     *
     * <p>{@code CompoundTag.toString()} returns a single line, so splitting on newlines would
     * put the entire tag in row one and leave the rest empty. Splitting at commas that sit at
     * depth one -- ignoring those inside nested tags or inside quoted strings -- gives one
     * readable row per key.</p>
     */
    static List<String> split(String snbt) {
        List<String> result = new ArrayList<>();
        if (snbt == null || snbt.isBlank()) {
            result.add("{}");
            return result;
        }

        StringBuilder current = new StringBuilder();
        int depth = 0;
        char quote = 0;
        boolean escaped = false;

        for (char c : snbt.toCharArray()) {
            if (escaped) {
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (quote != 0) {
                // The other kind of quote is an ordinary letter in here.
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if ((c == '{' || c == '[')) {
                depth++;
            } else if ((c == '}' || c == ']')) {
                depth--;
            } else if (c == ',' && depth == 1) {
                current.append(',');
                result.add(current.toString());
                current.setLength(0);
                continue;
            }
            current.append(c);
        }

        if (!current.isEmpty()) result.add(current.toString());
        return result;
    }

    /**
     * Rejoins the rows into one tag.
     *
     * <p>Blank rows are skipped rather than concatenated: they exist only to give the staff
     * member somewhere to type, and an empty row must never turn a valid tag into a broken
     * one.</p>
     */
    static String join(List<String> lines) {
        StringBuilder builder = new StringBuilder();
        for (String line : lines) {
            if (line.isBlank()) continue;
            builder.append(line.trim());
        }
        return builder.toString();
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
