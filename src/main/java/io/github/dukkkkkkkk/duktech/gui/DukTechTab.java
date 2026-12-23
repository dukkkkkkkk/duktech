package io.github.dukkkkkkkk.duktech.gui;

import io.github.dukkkkkkkk.duktech.font.FontLibrary;
import io.github.dukkkkkkkk.duktech.music.MusicChatModule;
import io.github.dukkkkkkkk.duktech.music.MusicWatcher;
import me.hackware.api.gui.ClickGuiHost;
import me.hackware.api.gui.ClickGuiTab;
import me.hackware.api.gui.TabHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;

/** The DukTech tab in the ClickGUI: music on the left, fonts on the right. */
public final class DukTechTab extends ClickGuiTab {

    public static final String ID = "duktech:clickgui:duktech";

    private static final int GAP = 6;

    private final Ui ui = new Ui();
    private final MusicPanel music;
    private final FontPanel fonts;

    public DukTechTab(MusicChatModule chat, MusicWatcher watcher, FontLibrary library) {
        super(ID, "DukTech", 1000); // after the built-in tabs
        this.music = new MusicPanel(chat, watcher);
        this.fonts = new FontPanel(library);
    }

    /** Shows a message at the bottom of the fonts panel. */
    public void say(String text) { fonts.say(text); }

    @Override
    public void render(TabHost host, GuiGraphics g, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        int top = 28;
        if (host instanceof ClickGuiHost gui) {
            font = gui.font();
            int[] bar = gui.tabBarBounds();
            top = (bar == null ? gui.getTabBarHeight() : bar[3]) + 8;
        }

        int width = Math.min(host.screenWidth() - 16, 520);
        int height = Math.min(host.screenHeight() - top - 8, 300);
        int x = (host.screenWidth() - width) / 2;
        int musicWidth = Math.max(130, Math.min(170, width / 3));

        ui.begin(g, font, mouseX, mouseY);
        music.render(ui, x, top, musicWidth, Math.min(height, 196));
        fonts.render(ui, x + musicWidth + GAP, top, width - musicWidth - GAP, height);
    }

    @Override
    public boolean mouseClicked(TabHost host, double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        return fonts.mouseClicked(mouseX, mouseY, button) || ui.click(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(TabHost host, double mouseX, double mouseY) { return fonts.mouseDragged(mouseY); }

    @Override
    public void mouseReleased(TabHost host, double mouseX, double mouseY, int button) { fonts.mouseReleased(); }

    @Override
    public boolean mouseScrolled(TabHost host, double mouseX, double mouseY, double amount) {
        return fonts.mouseScrolled(mouseX, mouseY, amount);
    }

    // The "pre" versions come before Hackware's shortcuts, so typing in the search box doesn't trigger them.
    @Override
    public boolean preKeyPressed(TabHost host, KeyEvent event) { return fonts.keyPressed(event); }

    @Override
    public boolean preCharTyped(TabHost host, int codepoint) { return fonts.charTyped(codepoint); }

    @Override
    public void onDeactivate(TabHost host) { close(); }

    @Override
    public void onClose(TabHost host) { close(); }

    /** Frees the textures. Safe to call more than once; drawing the tab again brings them back. */
    public void close() {
        music.close();
        fonts.close();
    }
}
