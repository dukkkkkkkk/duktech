package io.github.dukkkkkkkk.duktech.jelly;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import me.hackware.api.event.SubscribeEvent;
import me.hackware.api.event.impl.Render2DEvent;
import me.hackware.api.module.Category;
import me.hackware.api.module.Module;
import me.hackware.api.setting.impl.BooleanSetting;
import me.hackware.api.setting.impl.ColorSetting;
import me.hackware.api.setting.impl.NumberSetting;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix3x2fStack;

/**
 * Falling six-armed snowflakes drawn over the game every frame.
 * Near flakes are bigger, brighter and faster than far ones, so it has depth.
 */
public final class SnowfallModule extends Module {

    private final NumberSetting<Integer> amount = addSettings(
            new NumberSetting<>("Amount", "How many snowflakes are on screen.", 140).min(10).max(500).step(5));
    private final NumberSetting<Double> size = addSettings(
            new NumberSetting<>("Size", "How big the snowflakes are.", 1.0).min(0.3).max(3.0).step(0.05));
    private final NumberSetting<Double> speed = addSettings(
            new NumberSetting<>("Speed", "How fast they fall.", 1.0).min(0.1).max(3.0).step(0.05));
    private final NumberSetting<Double> wind = addSettings(
            new NumberSetting<>("Wind", "Sideways drift. Negative = left, positive = right.", 0.3).min(-3.0).max(3.0).step(0.05));
    private final ColorSetting color = addSettings(
            new ColorSetting("Color", "Snowflake colour.", 0xFFFFFF));
    private final NumberSetting<Double> opacity = addSettings(
            new NumberSetting<>("Opacity", "How solid the snowflakes are.", 0.85).min(0.1).max(1.0).step(0.01));
    private final BooleanSetting spin = addSettings(
            new BooleanSetting("Spin", "Snowflakes slowly rotate as they fall.", true));

    private static final float ARM_STEP = (float) (Math.PI / 3.0);

    private final List<Flake> flakes = new ArrayList<>();
    private final Random rng = new Random();
    private long lastNanos;

    public SnowfallModule(Category category) {
        super("Snowfall", "Snowflakes falling over your screen.", category);
    }

    @Override
    protected void onDisable() {
        flakes.clear();
        lastNanos = 0;
    }

    @SubscribeEvent
    public void onRender(Render2DEvent event) {
        int w = event.getScreenWidth();
        int h = event.getScreenHeight();
        if (w <= 0 || h <= 0) return;

        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0f : Math.min((now - lastNanos) / 1_000_000_000f, 0.05f);
        lastNanos = now;

        syncCount(w, h);

        float spd = speed.get().floatValue();
        float wnd = wind.get().floatValue();
        float sz = size.get().floatValue();
        int rgb = color.toARGB() & 0x00FFFFFF;
        double op = opacity.get();
        boolean spinning = spin.get();

        GuiGraphics g = event.getGraphics();
        Matrix3x2fStack pose = g.pose();

        for (Flake f : flakes) {
            // move
            f.y += f.fall * spd * dt;
            f.x += (wnd * 14f * f.depth + (float) Math.sin(f.phase + f.y * 0.035f) * 7f * f.depth) * dt;
            if (spinning) f.rot += f.spinRate * dt;

            // wrap around the screen
            if (f.y > h + 12) {
                f.y = -12;
                f.x = rng.nextFloat() * w;
            }
            if (f.x < -12) f.x += w + 24;
            if (f.x > w + 12) f.x -= w + 24;

            int alpha = (int) Math.round(op * 255 * (0.35 + 0.65 * f.depth));
            int col = (Math.max(0, Math.min(255, alpha)) << 24) | rgb;
            float s = sz * f.scale;

            pose.pushMatrix();
            pose.translate(f.x, f.y);
            if (s < 0.28f) {
                // far away: just a soft dot
                pose.scale(Math.max(s * 3f, 0.5f), Math.max(s * 3f, 0.5f));
                g.fill(-1, -1, 1, 1, col);
            } else {
                pose.rotate(f.rot);
                pose.scale(s, s);
                for (int i = 0; i < 3; i++) {
                    g.fill(-8, -1, 8, 1, col);   // arm (two arms per pass)
                    g.fill(4, -3, 5, 3, col);    // little branches near each tip
                    g.fill(-5, -3, -4, 3, col);
                    pose.rotate(ARM_STEP);
                }
            }
            pose.popMatrix();
        }
    }

    private void syncCount(int w, int h) {
        int target = amount.get();
        while (flakes.size() < target) {
            Flake f = new Flake();
            f.depth = 0.3f + 0.7f * rng.nextFloat() * rng.nextFloat(); // more far flakes than near
            f.x = rng.nextFloat() * w;
            f.y = rng.nextFloat() * h;
            f.fall = 14f + 40f * f.depth + rng.nextFloat() * 8f;
            f.scale = (0.12f + 0.38f * f.depth) * (0.8f + 0.4f * rng.nextFloat());
            f.phase = rng.nextFloat() * 6.283f;
            f.rot = rng.nextFloat() * ARM_STEP;
            f.spinRate = (rng.nextFloat() - 0.5f) * 1.6f;
            flakes.add(f);
        }
        while (flakes.size() > target) {
            flakes.remove(flakes.size() - 1);
        }
    }

    private static final class Flake {
        float x, y, fall, scale, depth, phase, rot, spinRate;
    }
}
