package io.github.dukkkkkkkk.duktech.gui;

import java.util.ArrayList;
import java.util.List;

import io.github.dukkkkkkkk.duktech.font.FontCatalog;
import io.github.dukkkkkkkk.duktech.font.FontLibrary;
import io.github.dukkkkkkkk.duktech.font.FontPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Browse Google Fonts and the fonts on this PC, preview them, and use one in Hackware. */
final class FontPanel {

    private static final int ROW = 14;
    private static final String ALL = "All";
    private static final String ON_THIS_PC = "On this PC";
    private static final long MESSAGE_NANOS = 5_000_000_000L;

    private final FontLibrary library;
    private final FontPreview preview;

    private EditBox search;
    private String filter = ALL;
    private List<FontCatalog.Family> rows = List.of();
    private double scroll;
    private boolean draggingThumb;
    private String selected;
    private List<FontLibrary.Target> targets;
    private String message = "";
    private long messageUntil;

    // The list's place on screen, from the last frame, for the mouse.
    private int listX, listY, listW, listH;

    FontPanel(FontLibrary library) {
        this.library = library;
        this.preview = new FontPreview(library);
    }

    void render(Ui ui, int x, int y, int w, int h) {
        if (search == null) createSearch(ui);
        if (targets == null) targets = library.targets();

        ui.panel(x, y, w, h, "Fonts");
        int left = x + 8;
        int inner = w - 16;
        ui.button(x + w - 8 - 72, y + 3, 72, 13, "Default font", false, () -> say(library.reset()));

        // Search
        int top = y + 24;
        ui.round(left, top, inner, 14, Ui.alpha(0x000000, 0x60));
        search.setX(left + 5);
        search.setY(top + 3);
        search.setWidth(inner - 10);
        search.render(ui.g, 0, 0, 0);

        // Kinds: wrap onto more lines if the panel is narrow.
        int cx = left;
        int cy = top + 18;
        List<String> filters = new ArrayList<>(List.of(ALL, ON_THIS_PC));
        filters.addAll(FontCatalog.CATEGORIES);
        for (String f : filters) {
            int cw = ui.font.width(f) + 8;
            if (cx + cw > left + inner) {
                cx = left;
                cy += 15;
            }
            ui.button(cx, cy, cw, 13, f, f.equals(filter), () -> {
                filter = f;
                refresh();
            });
            cx += cw + 3;
        }

        // From the bottom up: message, which settings to change, preview. The list gets the rest.
        int bottom = y + h - 13;
        boolean showMessage = System.nanoTime() - messageUntil < 0;
        ui.text(ui.fit(showMessage ? message : "Click a font to use it. Fonts are saved in config/duktech/fonts", inner),
                left, bottom, showMessage ? ui.accent() : ui.dim());
        if (targets.size() > 1) {
            bottom -= 17;
            int tx = left;
            for (FontLibrary.Target t : targets) {
                int tw = Math.min(ui.font.width(t.label()) + 8, inner);
                if (tx + tw > left + inner) break;
                ui.button(tx, bottom, tw, 13, t.label(), library.isOn(t), () -> library.toggle(t));
                tx += tw + 3;
            }
        }
        bottom -= 26;
        int previewY = bottom;

        listX = left;
        listY = cy + 17;
        listW = inner;
        listH = Math.max(ROW, previewY - 4 - listY);
        String hovered = renderList(ui);

        ui.round(left, previewY, inner, 22, Ui.alpha(0x000000, 0x60));
        String shown = hovered != null ? hovered : selected;
        if (shown == null) {
            ui.centered("Point at a font to preview it", left + inner / 2, previewY + 7, ui.dim());
        } else if (library.isAvailable(shown)) {
            preview.draw(ui.g, shown, left + 5, previewY + 2, inner - 10, 18, Minecraft.getInstance().getWindow().getGuiScale());
        } else {
            ui.centered(ui.fit("Click to download " + shown, inner - 10), left + inner / 2, previewY + 7, ui.dim());
        }
    }

    /** Returns the font under the mouse, or null. */
    private String renderList(Ui ui) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll));
        ui.round(listX, listY, listW, listH, Ui.alpha(0x000000, 0x40));
        if (rows.isEmpty()) {
            ui.centered("No fonts match", listX + listW / 2, listY + listH / 2 - 4, ui.dim());
            return null;
        }

        String hovered = null;
        ui.g.enableScissor(listX, listY + 1, listX + listW, listY + listH - 1);
        for (int i = (int) (scroll / ROW); i < rows.size(); i++) {
            int y = listY + 1 + i * ROW - (int) scroll;
            if (y >= listY + listH) break;
            FontCatalog.Family f = rows.get(i);

            // Only the part inside the list can be clicked.
            int from = Math.max(y, listY);
            int height = Math.min(y + ROW, listY + listH) - from;
            boolean hover = ui.over(listX, from, listW - 6, height);
            if (hover) hovered = f.name();
            if (hover || f.name().equals(selected)) {
                ui.g.fill(listX + 1, y, listX + listW - 6, y + ROW, Ui.alpha(hover ? ui.text() : ui.accent(), 0x24));
            }
            if (height > 0) ui.clickable(listX, from, listW - 6, height, () -> pick(f));

            boolean ready = library.isAvailable(f.name());
            String action = library.isDownloading(f.name()) ? "Getting..." : isUsing(f.name()) ? "Using" : ready ? "Use" : "Get";
            int right = listX + listW - 10 - ui.font.width(action);
            ui.text(action, right, y + 3, ready ? ui.accent() : ui.dim());
            ui.text(ui.fit(f.name(), right - listX - 12), listX + 5, y + 3, ui.text());
        }
        ui.g.disableScissor();

        if (maxScroll() > 0) {
            int thumb = thumbHeight();
            int ty = listY + 1 + (int) ((listH - 2 - thumb) * scroll / maxScroll());
            ui.g.fill(listX + listW - 4, ty, listX + listW - 2, ty + thumb, Ui.alpha(ui.text(), draggingThumb ? 0x90 : 0x50));
        }
        return hovered;
    }

    // ── picking ──────────────────────────────────────────────

    private void pick(FontCatalog.Family f) {
        selected = f.name();
        if (library.isAvailable(f.name())) {
            say(library.use(f.name()));
        } else if (!library.isDownloading(f.name())) {
            library.download(f).whenComplete((ok, error) -> {
                if (error != null) say("Couldn't get " + f.name() + ": " + error.getMessage());
                else say("Got " + f.name() + ". Click it again to use it");
            });
        }
    }

    private boolean isUsing(String name) {
        for (FontLibrary.Target t : targets) {
            if (library.isOn(t) && name.equalsIgnoreCase(t.setting().get())) return true;
        }
        return false;
    }

    void say(String text) {
        message = text;
        messageUntil = System.nanoTime() + MESSAGE_NANOS;
    }

    // ── list ─────────────────────────────────────────────────

    private void refresh() {
        scroll = 0;
        String query = search.getValue();
        if (!filter.equals(ON_THIS_PC)) {
            rows = FontCatalog.search(query, filter.equals(ALL) ? null : filter);
            return;
        }
        List<FontCatalog.Family> found = new ArrayList<>();
        for (String name : library.availableNames()) {
            if (name.toLowerCase().contains(query.toLowerCase())) found.add(new FontCatalog.Family(name, "", ""));
        }
        rows = found;
    }

    private double maxScroll() { return Math.max(0, rows.size() * ROW + 2 - listH); }

    private int thumbHeight() { return Math.max(12, (listH - 2) * listH / (rows.size() * ROW + 2)); }

    private void scrollToMouse(double my) {
        int thumb = thumbHeight();
        scroll = maxScroll() * Math.max(0, Math.min(1, (my - listY - 1 - thumb / 2.0) / Math.max(1, listH - 2 - thumb)));
    }

    // ── input ────────────────────────────────────────────────

    private void createSearch(Ui ui) {
        search = new EditBox(ui.font, 0, 0, 100, 10, Component.literal("Search fonts"));
        search.setBordered(false);
        search.setMaxLength(60);
        search.setHint(Component.literal("Search fonts..."));
        search.setResponder(s -> refresh());
        refresh();
    }

    /** Returns whether the click was used. Buttons get it otherwise. */
    boolean mouseClicked(double mx, double my, int button) {
        if (search == null) return false;
        boolean inSearch = Ui.in(mx, my, search.getX() - 5, search.getY() - 3, search.getWidth() + 10, 14);
        search.setFocused(inSearch);
        if (inSearch) {
            search.onClick(new MouseButtonEvent(mx, my, new MouseButtonInfo(button, 0)), false);
            return true;
        }
        if (maxScroll() > 0 && Ui.in(mx, my, listX + listW - 6, listY, 6, listH)) {
            draggingThumb = true;
            scrollToMouse(my);
            return true;
        }
        return false;
    }

    boolean mouseDragged(double my) {
        if (draggingThumb) scrollToMouse(my);
        return draggingThumb;
    }

    void mouseReleased() { draggingThumb = false; }

    boolean mouseScrolled(double mx, double my, double amount) {
        if (!Ui.in(mx, my, listX, listY, listW, listH)) return false;
        scroll -= amount * ROW * 3;
        return true;
    }

    boolean keyPressed(KeyEvent event) {
        if (search == null || !search.isFocused()) return false;
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) return false; // still closes the GUI
        if (event.key() == GLFW.GLFW_KEY_ENTER) search.setFocused(false);
        else search.keyPressed(event);
        return true; // typing must not trigger Hackware's shortcuts
    }

    boolean charTyped(int codepoint) {
        if (search == null || !search.isFocused()) return false;
        search.charTyped(new CharacterEvent(codepoint, 0));
        return true;
    }

    void close() {
        preview.close();
        targets = null; // look again next time, modules may have changed
        draggingThumb = false;
        if (search != null) search.setFocused(false);
    }
}
