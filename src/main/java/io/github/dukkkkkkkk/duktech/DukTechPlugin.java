package io.github.dukkkkkkkk.duktech;

import io.github.dukkkkkkkk.duktech.font.FontLibrary;
import io.github.dukkkkkkkk.duktech.gui.DukTechTab;
import io.github.dukkkkkkkk.duktech.jelly.JellyCommand;
import io.github.dukkkkkkkk.duktech.jelly.JellyShader;
import io.github.dukkkkkkkk.duktech.jelly.JellySkyShader;
import io.github.dukkkkkkkk.duktech.jelly.JellyThemeModule;
import io.github.dukkkkkkkk.duktech.jelly.SnowfallModule;
import io.github.dukkkkkkkk.duktech.music.MusicChatModule;
import io.github.dukkkkkkkk.duktech.music.MusicWatcher;
import io.github.dukkkkkkkk.duktech.music.SongCommand;
import me.hackware.api.gui.TabHost;
import me.hackware.api.module.Category;
import me.hackware.api.plugin.Plugin;
import me.hackware.api.plugin.PluginContext;
import net.minecraft.client.Minecraft;

/** DukTech: everything from the Jelly plugin, plus MusicChat, a font browser and a ClickGUI tab. */
public final class DukTechPlugin implements Plugin {

    /** Packed RRGGBBAA, as registerCategory expects. Bubble-gum pink. */
    private static final int CATEGORY_COLOR = 0xFF5FA8FF;

    private JellyThemeModule themeModule;
    private DukTechTab tab;

    @Override
    public void onEnable(PluginContext ctx) {
        ctx.registerShader(JellyShader::new);
        ctx.registerShader(JellySkyShader::new);

        Category category = ctx.registerCategory("duktech", "DukTech", CATEGORY_COLOR);

        themeModule = new JellyThemeModule(category, ctx.logger());
        ctx.registerModule(themeModule);
        ctx.registerCommand(new JellyCommand(themeModule));
        ctx.registerModule(new SnowfallModule(category));

        MusicChatModule music = new MusicChatModule(category, ctx.logger());
        ctx.registerModule(music);
        ctx.registerCommand(new SongCommand(music));

        FontLibrary fonts = new FontLibrary(ctx.logger());
        fonts.registerAll(ctx);
        tab = new DukTechTab(music, new MusicWatcher(music, ctx.logger()), fonts);
        ctx.registerClickGuiTab(tab);
        finishFontChange(fonts);

        ctx.logger().info("DukTech loaded.");
    }

    /** If we were reloaded to pick up a new font, switch to it and go back to where the player was. */
    private void finishFontChange(FontLibrary fonts) {
        String name = fonts.takePending();
        if (name == null) return;
        DukTechTab newTab = tab;
        // Once everything is registered.
        Minecraft.getInstance().execute(() -> {
            newTab.say(fonts.apply(name));
            if (Minecraft.getInstance().screen instanceof TabHost host) host.switchTab(DukTechTab.ID);
        });
    }

    @Override
    public void onDisable() {
        if (tab != null) tab.close();

        // The loader unregisters everything from the context; the theme swap is
        // the one thing it can't see, so put the original theme back ourselves.
        if (themeModule != null) {
            themeModule.restoreTheme();
        }
    }
}
