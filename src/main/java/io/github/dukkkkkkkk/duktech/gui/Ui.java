package io.github.dukkkkkkkk.duktech.gui;

import java.util.ArrayList;
import java.util.List;

import me.hackware.api.gui.GuiConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Drawing helpers for the DukTech tab. Colours come from Hackware's ClickGUI, so JellyTheme recolours
 * the tab too. Buttons are made fresh every frame: drawing one also makes it clickable.
 */
final class Ui {

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    GuiGraphics g;
    Font font;
    private int mouseX, mouseY;
    private final List<Hit> hits = new ArrayList<>();

    void begin(GuiGraphics g, Font font, int mouseX, int mouseY) {
        this.g = g;
        this.font = font;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        hits.clear();
    }

    // ── colours (ARGB) ───────────────────────────────────────

    int text()   { return opaque(GuiConstants.TEXT_WHITE); }
    int dim()    { return opaque(GuiConstants.TEXT_GRAY); }
    int accent() { return opaque(GuiConstants.TAB_ACCENT); }

    static int opaque(int rgb) { return 0xFF000000 | rgb; }

    static int alpha(int rgb, int alpha) { return alpha << 24 | (rgb & 0xFFFFFF); }

    // ── shapes ───────────────────────────────────────────────

    void panel(int x, int y, int w, int h, String title) {
        // At least mostly solid, whatever the theme says, so the text stays readable over the game.
        round(x, y, w, h, alpha(GuiConstants.PANEL_BG, Math.max(GuiConstants.PANEL_BG >>> 24, 0xD8)));
        text(title, x + 8, y + 7, accent());
        g.fill(x + 8, y + 18, x + w - 8, y + 19, alpha(text(), 0x20));
    }

    void round(int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + 1, color);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, color);
        g.fill(x, y + 2, x + w, y + h - 2, color);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
    }

    // ── text ─────────────────────────────────────────────────

    void text(String s, int x, int y, int color) {
        g.drawString(font, s, x, y, color, false);
    }

    void centered(String s, int cx, int y, int color) {
        text(s, cx - font.width(s) / 2, y, color);
    }

    /** Shortened with "..." if it's wider than {@code w}. */
    String fit(String s, int w) {
        if (font.width(s) <= w) return s;
        return font.plainSubstrByWidth(s, Math.max(0, w - font.width("..."))).stripTrailing() + "...";
    }

    // ── things to click ──────────────────────────────────────

    boolean over(int x, int y, int w, int h) { return in(mouseX, mouseY, x, y, w, h); }

    static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    void clickable(int x, int y, int w, int h, Runnable action) {
        hits.add(new Hit(x, y, w, h, action));
    }

    /** A button. {@code on} draws it filled with the accent colour. */
    void button(int x, int y, int w, int h, String label, boolean on, Runnable action) {
        boolean hover = over(x, y, w, h);
        round(x, y, w, h, on ? alpha(accent(), hover ? 0xFF : 0xD0) : alpha(text(), hover ? 0x38 : 0x1C));
        centered(fit(label, w - 4), x + w / 2, y + (h - 8) / 2 + (h % 2), on ? onAccent() : text());
        clickable(x, y, w, h, action);
    }

    /** Black or white, whichever is readable on the accent colour. */
    private int onAccent() {
        int c = accent();
        int brightness = (c >> 16 & 0xFF) * 3 + (c >> 8 & 0xFF) * 6 + (c & 0xFF);
        return brightness > 1500 ? 0xFF101010 : 0xFFFFFFFF;
    }

    boolean click(double mx, double my) {
        for (int i = hits.size() - 1; i >= 0; i--) { // last drawn is on top
            Hit h = hits.get(i);
            if (in(mx, my, h.x, h.y, h.w, h.h)) {
                h.action.run();
                return true;
            }
        }
        return false;
    }
}
