package io.github.dukkkkkkkk.duktech.font;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.concurrent.CompletableFuture;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.dukkkkkkkk.duktech.gui.ImageTexture;
import net.minecraft.client.gui.GuiGraphics;

/** Draws a line of sample text in a font Hackware may not have loaded yet, by drawing it to an image. */
public final class FontPreview {

    private static final String SAMPLE = "The quick brown fox jumps over 0123456789";

    private final FontLibrary library;
    private final ImageTexture texture = new ImageTexture("font_preview");
    private String wanted;
    private volatile Rendered ready;

    /** {@code image} is null if the font couldn't be drawn. */
    private record Rendered(String key, BufferedImage image) {}

    public FontPreview(FontLibrary library) {
        this.library = library;
    }

    /** Draws the sample, or nothing while it's still being made. {@code scale} is real pixels per GUI pixel. */
    public void draw(GuiGraphics g, String font, int x, int y, int w, int h, double scale) {
        int pw = (int) Math.ceil(w * scale);
        int ph = (int) Math.ceil(h * scale);
        String key = font + "\n" + pw + "x" + ph;
        if (!key.equals(wanted)) {
            wanted = key;
            texture.clear();
            // Reading a font can take a moment, so not on the game thread.
            CompletableFuture.runAsync(() -> ready = new Rendered(key, render(font, pw, ph)));
        }
        Rendered r = ready;
        if (r != null && r.key.equals(key)) {
            ready = null;
            if (r.image != null) texture.set(toNative(r.image));
        }
        texture.draw(g, x, y, w, h);
    }

    public void close() {
        texture.clear();
        wanted = null;
    }

    private BufferedImage render(String name, int w, int h) {
        try {
            Font font = library.previewFont(name);
            if (font == null) return null;
            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            // As tall as fits, then narrower if the line is too long.
            float size = h * 0.7f;
            g.setFont(font.deriveFont(size));
            int width = g.getFontMetrics().stringWidth(SAMPLE);
            if (width > w) g.setFont(font.deriveFont(size * w / width * 0.98f));
            var m = g.getFontMetrics();
            g.drawString(SAMPLE, 0, (h - m.getHeight()) / 2 + m.getAscent());
            g.dispose();
            return image;
        } catch (Exception e) {
            return null; // no preview for a font Java can't draw
        }
    }

    private static NativeImage toNative(BufferedImage image) {
        NativeImage out = new NativeImage(image.getWidth(), image.getHeight(), false);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                out.setPixel(x, y, image.getRGB(x, y));
            }
        }
        return out;
    }
}
