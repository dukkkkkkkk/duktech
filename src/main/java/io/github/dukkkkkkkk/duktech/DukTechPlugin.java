package io.github.dukkkkkkkk.duktech;

import io.github.dukkkkkkkk.duktech.jelly.JellyCommand;
import io.github.dukkkkkkkk.duktech.jelly.JellyShader;
import io.github.dukkkkkkkk.duktech.jelly.JellySkyShader;
import io.github.dukkkkkkkk.duktech.jelly.JellyThemeModule;
import io.github.dukkkkkkkk.duktech.jelly.SnowfallModule;
import io.github.dukkkkkkkk.duktech.music.MusicChatModule;
import io.github.dukkkkkkkk.duktech.music.SongCommand;
import me.hackware.api.module.Category;
import me.hackware.api.plugin.Plugin;
import me.hackware.api.plugin.PluginContext;

/** DukTech: everything from the Jelly plugin, plus MusicChat. */
public final class DukTechPlugin implements Plugin {

    /** Packed RRGGBBAA, as registerCategory expects. Bubble-gum pink. */
    private static final int CATEGORY_COLOR = 0xFF5FA8FF;

    private JellyThemeModule themeModule;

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

        ctx.logger().info("DukTech loaded.");
    }

    @Override
    public void onDisable() {
        // The loader unregisters everything from the context; the theme swap is
        // the one thing it can't see, so put the original theme back ourselves.
        if (themeModule != null) {
            themeModule.restoreTheme();
        }
    }
}
