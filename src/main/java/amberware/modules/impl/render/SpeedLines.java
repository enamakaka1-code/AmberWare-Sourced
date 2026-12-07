package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.DrawEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import amberware.util.render.fx.FxMath;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3x2fStack;

public class SpeedLines extends ModuleStructure {
    public static SpeedLines getInstance() {
        return Instance.get(SpeedLines.class);
    }

    private static final float PRECISION = 8f;
    private static final int MAX_LINES = 240;

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown.")
            .value("When", "Look");

    private final MultiSelectSetting triggers = new MultiSelectSetting("Show when", "Which kinds of movement draw the lines.")
            .value("Sprinting", "Elytra", "Falling", "Any fast movement")
            .selected("Sprinting", "Elytra", "Falling")
            .visible(() -> page.isSelected("When"));
    private final SliderSettings minSpeed = new SliderSettings("Start speed", "Blocks per second where the lines start to appear.")
            .range(2f, 30f).setValue(6.5f)
            .visible(() -> page.isSelected("When"));
    private final SliderSettings fullSpeed = new SliderSettings("Full speed", "Blocks per second where the lines are strongest.")
            .range(5f, 80f).setValue(28f)
            .visible(() -> page.isSelected("When"));
    private final SliderSettings response = new SliderSettings("Response", "How quickly the lines react to speed changes.")
            .range(1f, 20f).setValue(6f)
            .visible(() -> page.isSelected("When"));
    private final BooleanSetting thirdPerson = new BooleanSetting("In third person", "Also draw the lines in third person.")
            .setValue(true)
            .visible(() -> page.isSelected("When"));

    private final SelectSetting style = new SelectSetting("Style",
            "Lines = thin flickering manga lines. Streaks = long glowing tapered streaks. "
                    + "Tunnel = a spinning ring of streaks with darkened edges. Warp = lines shooting out from the centre.")
            .value("Lines", "Streaks", "Tunnel", "Warp")
            .visible(() -> page.isSelected("Look"));
    private final FxColorMode color = new FxColorMode("Colour", "Custom", 0xFFFFFFFF, 0xFFB9C7FF, () -> page.isSelected("Look"));
    private final SliderSettings density = new SliderSettings("Density", "How many lines are drawn at full speed.")
            .range(10, MAX_LINES).setValue(90f)
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings length = new SliderSettings("Length", "How far the lines reach towards the centre.")
            .range(0.2f, 2f).setValue(1f)
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings thickness = new SliderSettings("Thickness", "Line width in pixels.")
            .range(0.25f, 4f).setValue(1f)
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings clearCentre = new SliderSettings("Clear centre", "Size of the empty area in the middle of the screen.")
            .range(0f, 0.8f).setValue(0.35f)
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings opacity = new SliderSettings("Opacity", "Maximum strength of the lines.")
            .range(0.05f, 1f).setValue(0.55f)
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings animSpeed = new SliderSettings("Animation speed", "How fast the lines flicker and travel.")
            .range(0.2f, 3f).setValue(1f)
            .visible(() -> page.isSelected("Look"));

    private Vec3d lastPos;
    private float speed;
    private float intensity;
    private long lastFrame;

    public SpeedLines() {
        super("SpeedLines", "Anime speed lines when you move fast", ModuleCategory.RENDER);
        settings(page, triggers, minSpeed, fullSpeed, response, thirdPerson,
                style, color.mode, color.first, color.second, density, length, thickness, clearCentre, opacity, animSpeed);
    }

    @Override
    public void activate() {
        lastPos = null;
        speed = 0f;
        intensity = 0f;
        lastFrame = 0L;
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null) return;
        Vec3d pos = mc.player.getEntityPos();
        speed = lastPos == null ? 0f : (float) pos.distanceTo(lastPos) * 20f;
        lastPos = pos;
    }

    private float targetIntensity() {
        if (mc.player == null) return 0f;
        boolean active = triggers.isSelected("Any fast movement")
                || triggers.isSelected("Sprinting") && mc.player.isSprinting()
                || triggers.isSelected("Elytra") && mc.player.isGliding()
                || triggers.isSelected("Falling") && !mc.player.isOnGround() && mc.player.getVelocity().y < -0.6;
        if (!active) return 0f;
        float lo = minSpeed.getValue(), hi = Math.max(lo + 0.5f, fullSpeed.getValue());
        return FxMath.clamp(0f, 1f, (speed - lo) / (hi - lo));
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float target = !thirdPerson.isValue() && !mc.options.getPerspective().isFirstPerson() ? 0f : targetIntensity();
        intensity = FxMath.lerp(intensity, target, FxMath.smoothing(response.getValue(), dt));
        if (intensity < 0.01f) return;

        DrawContext ctx = e.getDrawContext();
        float w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        float time = now / 1000f * animSpeed.getValue();
        int count = Math.max(1, Math.round(density.getInt() * (0.35f + 0.65f * intensity)));
        switch (style.getSelected()) {
            case "Streaks" -> streaks(ctx, w, h, time, count);
            case "Tunnel" -> tunnel(ctx, w, h, time, count);
            case "Warp" -> warp(ctx, w, h, time, count);
            default -> lines(ctx, w, h, time, count);
        }
    }

    private void lines(DrawContext ctx, float w, float h, float time, int count) {
        float cx = w / 2f, cy = h / 2f, reach = (float) Math.hypot(cx, cy);
        for (int i = 0; i < count; i++) {
            float cycle = time * (2.2f + hash(i, 1) * 2.5f) + hash(i, 2) * 10f;
            int generation = (int) Math.floor(cycle);
            float life = cycle - generation;
            if (life > 0.55f) continue;
            float fade = (float) Math.sin(life / 0.55f * Math.PI);
            float angle = hash(i * 31 + generation, 3) * (float) (Math.PI * 2);
            float len = reach * (0.18f + hash(i, generation) * 0.32f) * length.getValue();
            float outer = reach * 1.02f;
            float inner = Math.max(reach * clearCentre.getValue(), outer - len);
            int c = color.get(i * 7);
            line(ctx, cx, cy, angle, inner, outer, thickness.getValue() * (0.6f + hash(i, 4)),
                    FxColor.replAlpha(c, 0), FxColor.replAlpha(c, opacity.getValue() * intensity * fade));
        }
    }

    private void streaks(DrawContext ctx, float w, float h, float time, int count) {
        float cx = w / 2f, cy = h / 2f, reach = (float) Math.hypot(cx, cy);
        int n = Math.max(1, count / 2);
        for (int i = 0; i < n; i++) {
            float cycle = time * (1.1f + hash(i, 5) * 1.2f) + hash(i, 6) * 7f;
            int generation = (int) Math.floor(cycle);
            float life = cycle - generation;
            float fade = (float) Math.sin(life * Math.PI);
            float angle = hash(i * 17 + generation, 7) * (float) (Math.PI * 2);
            float len = reach * (0.35f + hash(i, generation + 9) * 0.4f) * length.getValue();
            float outer = reach * 1.05f;
            float inner = Math.max(reach * clearCentre.getValue(), outer - len);
            int c = color.get(i * 11);
            int white = FxColor.overCol(c, 0xFFFFFFFF, 0.6f);
            float a = opacity.getValue() * intensity * fade;
            line(ctx, cx, cy, angle, inner, outer, thickness.getValue() * 4f, FxColor.replAlpha(c, 0), FxColor.replAlpha(c, a * 0.3f));
            line(ctx, cx, cy, angle, inner, outer, thickness.getValue() * 1.2f, FxColor.replAlpha(white, 0), FxColor.replAlpha(white, a));
        }
    }

    private void tunnel(DrawContext ctx, float w, float h, float time, int count) {
        float cx = w / 2f, cy = h / 2f, reach = (float) Math.hypot(cx, cy);
        float spin = time * 0.6f;
        for (int i = 0; i < count; i++) {
            float base = (i + hash(i, 8) * 0.6f) / count * (float) (Math.PI * 2);
            float angle = base + spin * (0.6f + hash(i, 9) * 0.4f);
            float pulse = 0.5f + 0.5f * (float) Math.sin(time * 4f + hash(i, 10) * 20f);
            float outer = reach * 1.02f;
            float inner = outer - reach * (0.12f + 0.18f * pulse) * length.getValue();
            inner = Math.max(inner, reach * clearCentre.getValue());
            int c = color.get(i * 5);
            line(ctx, cx, cy, angle, inner, outer, thickness.getValue() * 2.2f,
                    FxColor.replAlpha(c, 0), FxColor.replAlpha(c, opacity.getValue() * intensity * (0.4f + 0.6f * pulse)));
        }
        int dark = FxColor.getColor(0, 0, 0, Math.round(150 * intensity * opacity.getValue()));
        int clear = FxColor.getColor(0, 0, 0, 0);
        int edge = Math.round(h * 0.22f);
        ctx.fillGradient(0, 0, Math.round(w), edge, dark, clear);
        ctx.fillGradient(0, Math.round(h) - edge, Math.round(w), Math.round(h), clear, dark);
    }

    private void warp(DrawContext ctx, float w, float h, float time, int count) {
        float cx = w / 2f, cy = h / 2f, reach = (float) Math.hypot(cx, cy);
        for (int i = 0; i < count; i++) {
            float cycle = time * (0.9f + hash(i, 11) * 0.9f) + hash(i, 12) * 5f;
            int generation = (int) Math.floor(cycle);
            float life = cycle - generation;
            float angle = hash(i * 13 + generation, 13) * (float) (Math.PI * 2);
            float travel = life * life;
            float inner = reach * (clearCentre.getValue() * 0.5f + travel * 1.1f);
            float outer = inner + reach * (0.04f + travel * 0.45f) * length.getValue();
            int c = color.get(i * 9);
            float a = opacity.getValue() * intensity * Math.min(1f, life * 4f) * (1f - life * 0.3f);
            line(ctx, cx, cy, angle, inner, outer, thickness.getValue() * (0.5f + travel * 1.5f),
                    FxColor.replAlpha(c, 0), FxColor.replAlpha(FxColor.overCol(c, 0xFFFFFFFF, 0.4f), a));
        }
    }

    private static void line(DrawContext ctx, float cx, float cy, float angle, float inner, float outer, float width,
                             int innerColor, int outerColor) {
        if (outer - inner < 0.5f || (innerColor >>> 24) + (outerColor >>> 24) == 0) return;
        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(cx + (float) Math.cos(angle) * inner, cy + (float) Math.sin(angle) * inner);
        m.rotate(angle - (float) (Math.PI / 2));
        m.scale(1f / PRECISION, 1f / PRECISION);
        int half = Math.max(1, Math.round(width * PRECISION / 2f));
        int len = Math.round((outer - inner) * PRECISION);
        ctx.fillGradient(-half, 0, half, len, innerColor, outerColor);
        m.popMatrix();
    }

    private static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / 16777215f;
    }
}
