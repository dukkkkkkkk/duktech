package io.github.dukkkkkkkk.duktech.jelly;

import java.util.LinkedHashMap;
import java.util.Map;

import me.hackware.api.event.SubscribeEvent;
import me.hackware.api.event.impl.MouseClickEvent;
import me.hackware.api.event.impl.Render2DEvent;
import me.hackware.api.event.impl.ScreenOpenEvent;
import me.hackware.api.event.impl.TickStartEvent;
import me.hackware.api.gui.GuiConstants;
import me.hackware.api.gui.GuiTheme;
import me.hackware.api.module.Category;
import me.hackware.api.module.Module;
import me.hackware.api.setting.impl.BooleanSetting;
import me.hackware.api.setting.impl.ColorSetting;
import me.hackware.api.setting.impl.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.slf4j.Logger;

/**
 * Turns the ClickGUI into jelly.
 *
 * <p>The classic panel ClickGUI reads its colours from the static fields in
 * {@link GuiConstants} and each panel header from {@link Category#getColor()}.
 * While this module is on, it writes jelly colours into both (every tick, so
 * nothing else can paint over them) and gives every category a jelly-bean
 * flavour. Turning it off puts back exactly what was there before.
 */
public final class JellyThemeModule extends Module {

    // ── settings ─────────────────────────────────────────────
    private final BooleanSetting flavours = addSettings(
            new BooleanSetting("Flavours", "Give every category its own jelly-bean colour. Off = all use Accent.", true));
    private final ColorSetting accent = addSettings(
            new ColorSetting("Accent", "Main jelly colour: tab highlight, hover, and categories when Flavours is off.", 0xFF5FA8));
    private final ColorSetting panel = addSettings(
            new ColorSetting("Panel Color", "Colour of the panels behind the module list.", 0x3A1030));
    private final NumberSetting<Double> seeThrough = addSettings(
            new NumberSetting<>("Panel Opacity", "Lower = more see-through jelly panels.", 0.85).min(0.3).max(1.0).step(0.01));
    private final ColorSetting text = addSettings(
            new ColorSetting("Text Color", "Main text colour.", 0xFFEAF5));
    private final BooleanSetting glow = addSettings(
            new BooleanSetting("Glow", "Soft glow around the panels, like light through jelly.", true));
    private final BooleanSetting shimmer = addSettings(
            new BooleanSetting("Shimmer", "Colours gently pulse as if light is moving through the jelly.", true));
    private final BooleanSetting hoverJiggle = addSettings(
            new BooleanSetting("Hover Jiggle", "The highlight under your cursor wobbles like jelly as you move over modules.", true));
    private final BooleanSetting clickBoing = addSettings(
            new BooleanSetting("Click Boing", "Clicking makes the headers and glow squish and bounce.", true));
    private final NumberSetting<Double> bounciness = addSettings(
            new NumberSetting<>("Bounciness", "How long the jelly keeps wobbling. Higher = wobblier.", 1.0).min(0.2).max(2.5).step(0.05));

    private final BooleanSetting jellyWobble = addSettings(
            new BooleanSetting("Jelly Wobble", "The whole GUI squishes and sways like a jelly on a plate when you open it or click.", true));
    private final NumberSetting<Double> wobbleStrength = addSettings(
            new NumberSetting<>("Wobble Strength", "How far the GUI squishes and sways.", 1.0).min(0.1).max(2.5).step(0.05));

    // Springs that drive the wobble: kicked by the mouse, settle on their own.
    private final Spring hoverSpring = new Spring();
    private final Spring clickSpring = new Spring();
    private final Spring squashSpring = new Spring(); // up/down squish of the whole GUI
    private final Spring swaySpring = new Spring();   // side-to-side sway of the top
    private GuiGraphics lastGraphics;
    private boolean pushedLast;
    private boolean wobbleBroken;
    private long lastFrameNanos;
    // Diagnostics for `.jelly`: proves which events actually reach us.
    long ticks, frames, clicks, kicks;
    private double anchorX = Double.NaN, anchorY = Double.NaN;

    /** Jelly-bean flavours for the built-in categories (ARGB). */
    private static final Map<Category, Integer> FLAVOURS = new LinkedHashMap<>();
    static {
        FLAVOURS.put(Category.COMBAT,   0xFFFF5C7A); // strawberry
        FLAVOURS.put(Category.PLAYER,   0xFFFFD45C); // lemon
        FLAVOURS.put(Category.RENDER,   0xFFB07CFF); // grape
        FLAVOURS.put(Category.UTILITY,  0xFF7CE88A); // lime
        FLAVOURS.put(Category.WORLD,    0xFFFF7FD9); // bubblegum
        FLAVOURS.put(Category.MOVEMENT, 0xFF6FB4FF); // blueberry
        FLAVOURS.put(Category.CLIENT,   0xFFFFA67A); // peach
    }

    private final Logger log;
    private Snapshot saved;
    private GuiTheme previousTheme;
    private boolean themeInstalled;

    public JellyThemeModule(Category category, Logger log) {
        super("JellyTheme", "Paints the ClickGUI in gummy jelly colours.", category);
        this.log = log;
    }

    // ── lifecycle ────────────────────────────────────────────

    @Override
    protected void onEnable() {
        if (saved == null) {
            saved = Snapshot.take();
        }
        installWidgetTheme();
        apply();
    }

    @Override
    protected void onDisable() {
        restoreTheme();
    }

    /** Puts every colour back the way it was. Safe to call more than once. */
    public void restoreTheme() {
        if (saved != null) {
            saved.restore();
            saved = null;
        }
        if (themeInstalled) {
            try {
                GuiTheme.install(previousTheme);
            } catch (RuntimeException | LinkageError ignored) {
                // nothing else to undo
            }
            themeInstalled = false;
        }
    }

    // Re-apply constantly: cheap, and wins against anything that re-writes the colours.
    @SubscribeEvent
    public void onTick(TickStartEvent event) {
        ticks++;
        // If frames aren't reaching us (no HUD pass), animate at tick rate instead.
        if (System.nanoTime() - lastFrameNanos > 100_000_000L) {
            stepSprings();
        }
        apply();
    }

    @SubscribeEvent
    public void onScreen(ScreenOpenEvent event) {
        anchorX = Double.NaN; // don't boing just because the GUI opened
        if (isJellyScreen(event.getScreen())) {
            squashSpring.kick(1.5);   // plop! like a jelly landing on the plate
            swaySpring.kick(0.6);
        }
        apply();
    }

    // Runs every frame (the HUD is drawn under the ClickGUI), so the wobble is smooth.
    @SubscribeEvent
    public void onFrame(Render2DEvent event) {
        frames++;
        stepSprings();
        apply();
        wobble(event);
    }

    /**
     * Squash + sway everything drawn after the HUD this frame — i.e. the open screen.
     * Anchored at the bottom centre, so the "base" stays on the plate and the top wobbles.
     */
    private void wobble(Render2DEvent event) {
        if (wobbleBroken) return;
        try {
            GuiGraphics g = event.getGraphics();
            Matrix3x2fStack pose = g.pose();
            if (g == lastGraphics && pushedLast) {
                pose.popMatrix(); // same GuiGraphics reused across frames: undo last frame's push
            }
            pushedLast = false;
            lastGraphics = g;

            if (!jellyWobble.get() || !isJellyScreen(Minecraft.getInstance().screen)) return;
            double sq = squashSpring.value();
            double sw = swaySpring.value();
            if (Math.abs(sq) < 0.003 && Math.abs(sw) < 0.003) return;

            float k = wobbleStrength.get().floatValue();
            float w = event.getScreenWidth();
            float h = event.getScreenHeight();
            float sy = 1f - 0.07f * k * (float) sq;      // squash down...
            float sx = 1f + 0.045f * k * (float) sq;     // ...and bulge out (keeps its volume)
            float shear = 0.06f * k * (float) sw;        // top sways sideways

            pose.pushMatrix();
            pose.translate(w / 2f, h);
            pose.mul(new Matrix3x2f(1f, 0f, shear, 1f, 0f, 0f));
            pose.scale(sx, sy);
            pose.translate(-w / 2f, -h);
            pushedLast = true;
        } catch (RuntimeException e) {
            wobbleBroken = true;
            log.warn("JellyTheme: GUI wobble turned off, this Hackware build doesn't allow it ({})", e.toString());
        }
    }

    /** Hackware / mod screens wobble; vanilla ones (chat, inventory, pause menu) don't. */
    private static boolean isJellyScreen(Object screen) {
        return screen != null && !screen.getClass().getName().startsWith("net.minecraft.");
    }

    @SubscribeEvent
    public void onClick(MouseClickEvent event) {
        clicks++;
        if (clickBoing.get() && Minecraft.getInstance().screen != null) {
            clickSpring.kick(1.6);
            hoverSpring.kick(0.8);
            squashSpring.kick(0.9);
            swaySpring.kick(Math.random() < 0.5 ? -0.4 : 0.4);
        }
    }

    private void stepSprings() {
        long now = System.nanoTime();
        double dt = lastFrameNanos == 0 ? 0.0 : Math.min((now - lastFrameNanos) / 1_000_000_000.0, 0.05);
        lastFrameNanos = now;

        Minecraft mc = Minecraft.getInstance();
        if (hoverJiggle.get() && mc.screen != null) {
            double mx = mc.mouseHandler.xpos();
            double my = mc.mouseHandler.ypos();
            if (Double.isNaN(anchorX)) {
                anchorX = mx;
                anchorY = my;
            } else {
                // Roughly one module row of movement = poke the jelly again.
                double step = 7.0 * Math.max(1, mc.getWindow().getGuiScale());
                if (Math.abs(my - anchorY) > step || Math.abs(mx - anchorX) > step * 3) {
                    hoverSpring.kick(0.9);
                    kicks++;
                    anchorX = mx;
                    anchorY = my;
                }
            }
        }

        double b = bounciness.get();
        hoverSpring.step(dt, b);
        clickSpring.step(dt, b);
        squashSpring.step(dt, b);
        swaySpring.step(dt, b);
    }

    /** Manually poke the jelly (used by `.jelly boing`). */
    void boing() {
        hoverSpring.kick(1.2);
        clickSpring.kick(1.6);
        squashSpring.kick(1.5);
        swaySpring.kick(0.7);
    }

    String status() {
        Minecraft mc = Minecraft.getInstance();
        return "enabled=" + isEnabled() + " ticks=" + ticks + " frames=" + frames + " clicks=" + clicks
                + " hoverKicks=" + kicks + " hover=" + String.format("%.2f", hoverSpring.value())
                + " click=" + String.format("%.2f", clickSpring.value())
                + " screen=" + (mc.screen == null ? "none" : mc.screen.getClass().getSimpleName())
                + " HOVER_BG=" + Integer.toHexString(GuiConstants.MODULE_HOVER_BG)
                + " HOVER_OVERLAYS=" + GuiConstants.HOVER_OVERLAYS
                + " wobble=" + (wobbleBroken ? "BROKEN" : String.format("%.2f/%.2f", squashSpring.value(), swaySpring.value()))
                + " pushed=" + pushedLast;
    }

    /** Damped spring: a kick sends it wobbling, it oscillates ~3x a second and settles. */
    private static final class Spring {
        double x, v;

        void kick(double strength) {
            v += strength * 18.0;
        }

        void step(double dt, double bounciness) {
            double k = 380.0;                     // stiffness → wobble speed
            double c = 6.5 / bounciness;          // damping → how long it wobbles
            int sub = 4;
            double h = dt / sub;
            for (int i = 0; i < sub; i++) {
                v += (-k * x - c * v) * h;
                x += v * h;
            }
            if (Math.abs(x) < 1e-4 && Math.abs(v) < 1e-3) { x = 0; v = 0; }
        }

        double value() {
            return Math.max(-1.0, Math.min(1.0, x));
        }
    }

    // ── the actual jelly ─────────────────────────────────────

    private void apply() {
        if (saved == null) return;
        Snapshot s = saved;

        double pulse = shimmer.get() ? Math.sin(System.nanoTime() / 1_000_000_000.0 * 2.2) : 0.0;
        double op = seeThrough.get();

        int acc = lighten(rgb(accent), 0.10 + 0.10 * pulse);
        int pnl = rgb(panel);
        int txt = rgb(text);

        GuiConstants.PANEL_BG        = withAlpha(darken(pnl, 0.25), scaleAlpha(s.panelBg, op));
        GuiConstants.MODULE_BG       = withAlpha(pnl,               scaleAlpha(s.moduleBg, op));
        GuiConstants.SETTING_BG      = withAlpha(darken(pnl, 0.15), scaleAlpha(s.settingBg, op));
        double hov = hoverSpring.value();   // -1..1, wobbling after you move over a module
        double clk = clickSpring.value();   // -1..1, wobbling after a click

        // Hovered row: overshoots bright, swings back dark, settles — like poking jelly.
        int hoverCol = lighten(mix(pnl, acc, clamp01(0.32 + 0.30 * hov)), 0.18 * hov);
        int baseHoverA = keepAlpha(s.moduleHoverBg) == 0 ? 0 : Math.max(keepAlpha(s.moduleHoverBg), 150);
        int hoverAlpha = baseHoverA == 0 ? 0
                : (int) Math.round(clamp01(baseHoverA / 255.0 + 0.30 * Math.abs(hov)) * 255);
        GuiConstants.MODULE_HOVER_BG = withAlpha(hoverCol, hoverAlpha);
        GuiConstants.DIM_OVERLAY_BASE = withAlpha(darken(pnl, 0.55), keepAlpha(s.dimOverlay));

        GuiConstants.TEXT_WHITE     = withAlpha(txt,                 keepAlpha(s.textWhite));
        GuiConstants.TEXT_GRAY      = withAlpha(mix(txt, acc, 0.35), keepAlpha(s.textGray));
        GuiConstants.TEXT_DARK_GRAY = withAlpha(mix(darken(txt, 0.40), acc, 0.30), keepAlpha(s.textDarkGray));

        GuiConstants.TAB_BAR_BG   = withAlpha(darken(pnl, 0.20), scaleAlpha(s.tabBarBg, op));
        GuiConstants.TAB_HOVER_BG = withAlpha(lighten(acc, 0.2 * hov), keepAlpha(s.tabHoverBg));
        GuiConstants.TAB_ACCENT   = withAlpha(lighten(acc, 0.25 * clk), keepAlpha(s.tabAccent));

        // Without this the hovered row has no fill at all, so there's nothing to jiggle.
        GuiConstants.HOVER_OVERLAYS = true;

        // The glow is drawn where the panel *would* be, so it can't wobble with it and would
        // "rip" away from the panel. Fade it out while the GUI wobbles, back in when it settles.
        double calm = 1.0;
        if (jellyWobble.get()) {
            calm = 1.0 - clamp01((Math.abs(squashSpring.value()) + Math.abs(swaySpring.value())) * 10.0);
        }
        if (glow.get()) {
            GuiConstants.PANEL_OUTLINE_GLOW = true;
            GuiConstants.PANEL_OUTLINE_GLOW_ALPHA = (int) Math.round(Math.max(0, Math.min(255,
                    (Math.max(s.glowAlpha, 140) + 110 * clk) * calm)));
        } else {
            GuiConstants.PANEL_OUTLINE_GLOW = s.glow;
            GuiConstants.PANEL_OUTLINE_GLOW_ALPHA = (int) Math.round(s.glowAlpha * calm);
        }

        for (Map.Entry<Category, Integer> e : FLAVOURS.entrySet()) {
            int base = flavours.get() ? e.getValue() & 0x00FFFFFF : rgb(accent);
            e.getKey().setColorOverride(0xFF000000 | lighten(base, 0.08 + 0.08 * pulse + 0.30 * clk));
        }
    }

    /** Also recolours Hackware's newer widget screens (tab bar, editors), if the client allows it. */
    private void installWidgetTheme() {
        if (themeInstalled) return;
        try {
            previousTheme = GuiTheme.get();
            GuiTheme.install(new JellyGuiTheme(previousTheme));
            themeInstalled = true;
        } catch (RuntimeException | LinkageError e) {
            log.debug("JellyTheme: widget theme not swappable on this build ({})", e.toString());
        }
    }

    private final class JellyGuiTheme implements GuiTheme {
        private final GuiTheme base;
        JellyGuiTheme(GuiTheme base) { this.base = base; }
        @Override public int accent()              { return withAlpha(GuiConstants.TAB_ACCENT, 255); }
        @Override public int panelBackground()     { return withAlpha(rgb(panel), (int) Math.round(seeThrough.get() * 255)); }
        @Override public int spotlightBackground() { return withAlpha(darken(rgb(panel), 0.55), keepAlpha(base.spotlightBackground())); }
        @Override public int textPrimary()         { return withAlpha(rgb(text), 255); }
        @Override public int textSecondary()       { return withAlpha(rgb(text), 0xC0); }
        @Override public int textTertiary()        { return withAlpha(rgb(text), 0x80); }
    }

    // ── saved state ──────────────────────────────────────────

    private static final class Snapshot {
        int panelBg, moduleBg, settingBg, moduleHoverBg, dimOverlay;
        int textWhite, textGray, textDarkGray, tabBarBg, tabHoverBg, tabAccent, glowAlpha;
        boolean glow, hoverOverlays;
        /** Category → previous override colour, or null if it had none. */
        final Map<Category, Integer> categories = new LinkedHashMap<>();

        static Snapshot take() {
            Snapshot s = new Snapshot();
            s.panelBg = GuiConstants.PANEL_BG;
            s.moduleBg = GuiConstants.MODULE_BG;
            s.settingBg = GuiConstants.SETTING_BG;
            s.moduleHoverBg = GuiConstants.MODULE_HOVER_BG;
            s.dimOverlay = GuiConstants.DIM_OVERLAY_BASE;
            s.textWhite = GuiConstants.TEXT_WHITE;
            s.textGray = GuiConstants.TEXT_GRAY;
            s.textDarkGray = GuiConstants.TEXT_DARK_GRAY;
            s.tabBarBg = GuiConstants.TAB_BAR_BG;
            s.tabHoverBg = GuiConstants.TAB_HOVER_BG;
            s.tabAccent = GuiConstants.TAB_ACCENT;
            s.glow = GuiConstants.PANEL_OUTLINE_GLOW;
            s.glowAlpha = GuiConstants.PANEL_OUTLINE_GLOW_ALPHA;
            s.hoverOverlays = GuiConstants.HOVER_OVERLAYS;
            for (Category c : FLAVOURS.keySet()) {
                int now = c.getColor();
                int def = c.getDefaultColor();
                // getDefaultColor may be ARGB or RRGGBBAA; treat either as "no override".
                boolean overridden = now != def && now != rrggbbaaToArgb(def);
                s.categories.put(c, overridden ? now : null);
            }
            return s;
        }

        void restore() {
            GuiConstants.PANEL_BG = panelBg;
            GuiConstants.MODULE_BG = moduleBg;
            GuiConstants.SETTING_BG = settingBg;
            GuiConstants.MODULE_HOVER_BG = moduleHoverBg;
            GuiConstants.DIM_OVERLAY_BASE = dimOverlay;
            GuiConstants.TEXT_WHITE = textWhite;
            GuiConstants.TEXT_GRAY = textGray;
            GuiConstants.TEXT_DARK_GRAY = textDarkGray;
            GuiConstants.TAB_BAR_BG = tabBarBg;
            GuiConstants.TAB_HOVER_BG = tabHoverBg;
            GuiConstants.TAB_ACCENT = tabAccent;
            GuiConstants.PANEL_OUTLINE_GLOW = glow;
            GuiConstants.PANEL_OUTLINE_GLOW_ALPHA = glowAlpha;
            GuiConstants.HOVER_OVERLAYS = hoverOverlays;
            for (Map.Entry<Category, Integer> e : categories.entrySet()) {
                if (e.getValue() == null) e.getKey().clearColorOverride();
                else e.getKey().setColorOverride(e.getValue());
            }
        }
    }

    // ── colour helpers (ints are ARGB) ───────────────────────

    private static int rgb(ColorSetting c) { return c.toARGB() & 0x00FFFFFF; }

    private static int keepAlpha(int argb) { return argb >>> 24; }

    private static double clamp01(double v) { return Math.max(0.0, Math.min(1.0, v)); }

    /** Original alpha scaled by opacity. If the original had no alpha byte (pure RGB), leave it that way. */
    private static int scaleAlpha(int argb, double opacity) {
        int a = argb >>> 24;
        return a == 0 ? 0 : (int) Math.round(a * opacity);
    }

    private static int withAlpha(int rgb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0x00FFFFFF);
    }

    private static int rrggbbaaToArgb(int c) { return (c << 24) | (c >>> 8); }

    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static int lighten(int rgb, double t) {
        return t >= 0 ? mix(rgb, 0xFFFFFF, t) : mix(rgb, 0x000000, -t);
    }

    private static int darken(int rgb, double t) { return mix(rgb, 0x000000, t); }
}
