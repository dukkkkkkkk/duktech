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

/** Candy-pink sky with a wobbling gummy sun and floating jelly bubbles (Ambience module). */
public final class JellySkyShader extends ShaderSource {

    private static final String GLSL = GlslResources.read(JellySkyShader.class, "jelly/shaders/jelly_sky.glsl");

    private final ColorSetting jellyColor = addSettings(
            new ColorSetting("Jelly Color", "Main colour of the sky and the sun.", 0xFF5FA8));
    private final ColorSetting shineColor = addSettings(
            new ColorSetting("Shine Color", "Colour of the sun glow and bubble highlights.", 0xFFFFFF));
    private final NumberSetting<Double> wobble = addSettings(
            new NumberSetting<>("Wobble", "How much the horizon, sun and bubbles jiggle.", 1.0).min(0.0).max(3.0).step(0.05));
    private final BooleanSetting bubbles = addSettings(
            new BooleanSetting("Bubbles", "Jelly bubbles floating in the sky.", true));

    private final ShaderProgram program = ShaderProgram.builder(GLSL)
            .uniform("u_JellyColor", jellyColor)
            .uniform("u_ShineColor", shineColor)
            .uniform("u_Wobble", wobble)
            .uniform("u_Bubbles", bubbles)
            .build();

    public JellySkyShader() {
        // Same "JELLY" id is fine: ids only need to be unique per surface.
        super("JELLY", ShaderSurface.SKY);
    }

    @Override
    public ShaderProgram program() {
        return program;
    }

    @Override
    public Set<ShaderTrait> traits() {
        // DIRECTIONAL is required for the sky surface (reads hw_ViewDir).
        return EnumSet.of(ShaderTrait.ANIMATED, ShaderTrait.OWN_COLORS, ShaderTrait.DIRECTIONAL);
    }
}
