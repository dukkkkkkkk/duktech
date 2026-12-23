package io.github.dukkkkkkkk.duktech.jelly;

import java.util.EnumSet;
import java.util.Set;

import me.hackware.api.setting.impl.BooleanSetting;
import me.hackware.api.setting.impl.ColorSetting;
import me.hackware.api.setting.impl.NumberSetting;
import me.hackware.api.shader.GlslResources;
import me.hackware.api.shader.ShaderProgram;
import me.hackware.api.shader.ShaderSource;
import me.hackware.api.shader.ShaderSurface;
import me.hackware.api.shader.ShaderTrait;

/**
 * Gummy jelly for the title screen (jiggling blobs) and for entity ESP / hands
 * (a wobbling, glossy, see-through material). One GLSL file; it switches on
 * {@code HW_SURFACE_MAIN_MENU}.
 */
public final class JellyShader extends ShaderSource {

    // Read once when the class loads, never on the render thread.
    private static final String GLSL = GlslResources.read(JellyShader.class, "jelly/shaders/jelly.glsl");

    private final ColorSetting jellyColor = addSettings(
            new ColorSetting("Jelly Color", "The main gummy colour.", 0xFF5FA8));
    private final ColorSetting shineColor = addSettings(
            new ColorSetting("Shine Color", "Colour of the glossy highlights and rim light.", 0xFFFFFF));
    private final NumberSetting<Double> wobble = addSettings(
            new NumberSetting<>("Wobble", "How much the jelly jiggles.", 1.0).min(0.0).max(3.0).step(0.05));
    private final NumberSetting<Double> shininess = addSettings(
            new NumberSetting<>("Shininess", "Strength of the glossy highlights.", 1.0).min(0.0).max(2.0).step(0.05));
    private final NumberSetting<Double> opacity = addSettings(
            new NumberSetting<>("Opacity", "How solid the jelly is on entities and hands.", 0.72).min(0.0).max(1.0).step(0.01));
    private final BooleanSetting bubbles = addSettings(
            new BooleanSetting("Bubbles", "Little air bubbles trapped inside.", true));
    private final BooleanSetting snow = addSettings(
            new BooleanSetting("Snow", "Snowflakes falling in front (title screen).", true));

    private final ShaderProgram program = ShaderProgram.builder(GLSL)
            .uniform("u_JellyColor", jellyColor)
            .uniform("u_ShineColor", shineColor)
            .uniform("u_Wobble", wobble)
            .uniform("u_Shininess", shininess)
            .uniform("u_Opacity", opacity)
            .uniform("u_Bubbles", bubbles)
            .uniform("u_Snow", snow)
            .build();

    public JellyShader() {
        super("JELLY", ShaderSurface.MAIN_MENU, ShaderSurface.ENTITIES, ShaderSurface.HANDS);
    }

    @Override
    public ShaderProgram program() {
        return program;
    }

    @Override
    public Set<ShaderSurface> homeSurfaces() {
        // Made for all three, so list it with the "home" shaders on each.
        return EnumSet.of(ShaderSurface.MAIN_MENU, ShaderSurface.ENTITIES, ShaderSurface.HANDS);
    }

    @Override
    public Set<ShaderTrait> traits() {
        return EnumSet.of(ShaderTrait.ANIMATED, ShaderTrait.OWN_COLORS, ShaderTrait.ALPHA);
    }
}
