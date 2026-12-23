package io.github.dukkkkkkkk.duktech.gui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** An image that isn't in a resource pack, drawn in the GUI. Game thread only. */
public final class ImageTexture {

    private final Identifier id;
    private int width, height; // 0 = nothing loaded

    public ImageTexture(String name) {
        this.id = Identifier.fromNamespaceAndPath("duktech", name);
    }

    /** Takes ownership of the image. */
    public void set(NativeImage image) {
        clear();
        width = image.getWidth();
        height = image.getHeight();
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, image));
    }

    public void clear() {
        if (width == 0) return;
        Minecraft.getInstance().getTextureManager().release(id);
        width = height = 0;
    }

    public boolean isLoaded() { return width != 0; }

    public void draw(GuiGraphics g, int x, int y, int w, int h) {
        if (width == 0) return;
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, w, h, width, height, width, height);
    }
}
