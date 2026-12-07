package amberware.modules.impl.render;

import amberware.Initialization;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.screens.clickgui.window.ColorTheme;
import amberware.screens.clickgui.window.ThemedLogo;
import amberware.util.render.Render2D;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class CustomCursor extends ModuleStructure {
    private static CustomCursor instance;

    private static final int MAX_PARTICLES = 160;

    public SliderSettings size = new SliderSettings("Size", "How big the star cursor is.")
            .range(8.0f, 28.0f)
            .setValue(13.0f);

    public SelectSetting colour = new SelectSetting("Colour",
            "Theme = recoloured to your ClickGUI theme. Original = the purple AmberWare star.")
            .value("Theme", "Original")
            .selected("Theme");

    public BooleanSetting glow = new BooleanSetting("Glow", "A soft glow around the star.")
            .setValue(true);

    public BooleanSetting tilt = new BooleanSetting("Lean",
            "The star leans in the direction you move the mouse and swings back when you stop.")
            .setValue(true);

    public BooleanSetting spin = new BooleanSetting("Spin", "The star slowly spins on its own.")
            .setValue(false);

    public BooleanSetting clickEffects = new BooleanSetting("Click effects",
            "Clicking squishes the star and sends out a ripple and a little burst of sparkles.")
            .setValue(true);

    public BooleanSetting trail = new BooleanSetting("Sparkle trail",
            "Moving the mouse quickly leaves a short trail of fading sparkles.")
            .setValue(true);

    public SliderSettings trailAmount = new SliderSettings("Trail amount", "How many sparkles the trail leaves.")
            .range(0.2f, 2.0f)
            .setValue(1.0f)
            .visible(() -> trail.isValue());

    private record Ripple(float x, float y, long start, int colour) {
    }

    private static final class Particle {
        float x, y, vx, vy, size, rotation, spin, life, maxLife;
    }

    private final List<Ripple> ripples = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();

    private float lastX = Float.NaN, lastY = Float.NaN;
    private float velocityX, velocityY;
    private float angle, angleVelocity;
    private float squash = 1f, squashVelocity;
    private boolean leftWasDown, rightWasDown;
    private float trailBudget;
    private long startNanos = System.nanoTime();

    public CustomCursor() {
        super("Cursor", "Turns the mouse pointer in the ClickGUI into the AmberWare star", ModuleCategory.RENDER);
        instance = this;
        settings(size, colour, glow, tilt, spin, clickEffects, trail, trailAmount);
        setState(true);
    }

    public static boolean active() {
        return instance != null && instance.isState();
    }

    public static void syncSystemCursor(long window, boolean guiOpen) {
        int mode = GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR);
        if (guiOpen && active()) {
            if (mode == GLFW.GLFW_CURSOR_NORMAL) GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_HIDDEN);
        } else if (mode == GLFW.GLFW_CURSOR_HIDDEN) {
            GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        }
    }

    public static void render(long window, float mx, float my, float dt, float alpha) {
        if (!active()) return;
        instance.draw(window, mx, my, Math.max(1e-4f, dt), alpha);
    }

    public static void reset() {
        if (instance == null) return;
        instance.lastX = Float.NaN;
        instance.ripples.clear();
        instance.particles.clear();
        instance.angle = 0f;
        instance.angleVelocity = 0f;
        instance.squash = 1f;
        instance.squashVelocity = 0f;
    }

    private void draw(long window, float mx, float my, float dt, float alpha) {
        Color accent = ColorTheme.getActive().accent;
        int accentRgb = accent.getRGB() | 0xFF000000;
        Identifier star = colour.isSelected("Original") ? ThemedLogo.originalStar() : ThemedLogo.star(accent);
        int glowColour = colour.isSelected("Original") ? 0xFFA66BFF : accentRgb;
        float s = size.getValue();

        if (Float.isNaN(lastX)) {
            lastX = mx;
            lastY = my;
        }
        float instantVx = (mx - lastX) / dt;
        float instantVy = (my - lastY) / dt;
        float smoothing = Math.min(1f, dt * 18f);
        velocityX += (instantVx - velocityX) * smoothing;
        velocityY += (instantVy - velocityY) * smoothing;

        boolean left = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean right = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        boolean pressed = (left && !leftWasDown) || (right && !rightWasDown);
        leftWasDown = left;
        rightWasDown = right;
        if (pressed && clickEffects.isValue()) {
            ripples.add(new Ripple(mx, my, System.nanoTime(), glowColour));
            burst(mx, my, s);
            squashVelocity -= 9f;
        }

        if (trail.isValue()) {
            float speed = (float) Math.hypot(velocityX, velocityY);
            if (speed > 140f) {
                trailBudget += dt * Math.min(70f, (speed - 140f) * 0.09f) * trailAmount.getValue();
                int count = (int) trailBudget;
                trailBudget -= count;
                for (int i = 0; i < count; i++) {
                    float t = (i + 1f) / (count + 1f);
                    spawnTrail(MathHelper.lerp(t, lastX, mx), MathHelper.lerp(t, lastY, my), s);
                }
            }
        }
        lastX = mx;
        lastY = my;

        float time = (System.nanoTime() - startNanos) / 1e9f;
        float targetAngle = 0f;
        if (tilt.isValue()) targetAngle += MathHelper.clamp(velocityX * 0.03f, -26f, 26f);
        if (spin.isValue()) targetAngle += time * 70f;
        else targetAngle += (float) Math.sin(time * 1.7f) * 3f;
        if (spin.isValue()) {
            angle = targetAngle;
        } else {
            angle = targetAngle + MathHelper.wrapDegrees(angle - targetAngle);
            angleVelocity += ((targetAngle - angle) * 180f - angleVelocity * 16f) * dt;
            angle += angleVelocity * dt;
        }
        boolean held = left || right;
        float squashTarget = held && clickEffects.isValue() ? 0.84f : 1f;
        squashVelocity += ((squashTarget - squash) * 420f - squashVelocity * 20f) * dt;
        squash = MathHelper.clamp(squash + squashVelocity * dt, 0.6f, 1.3f);

        drawRipples(s, alpha);
        drawParticles(star, dt, alpha);
        if (glow.isValue()) {
            float g = s * 0.55f;
            Render2D.softGlow(mx - g / 2f, my - g / 2f, g, g, g / 2f, s * 0.7f, withAlpha(glowColour, 0.38f * alpha));
        }
        float drawn = s * squash;
        drawStar(star, mx, my, drawn, angle, withAlpha(0xFFFFFFFF, alpha));
    }

    private void burst(float x, float y, float s) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int count = 7;
        float offset = random.nextFloat() * 360f;
        for (int i = 0; i < count; i++) {
            double a = Math.toRadians(offset + i * (360f / count) + random.nextFloat() * 20f);
            float speed = s * (4.5f + random.nextFloat() * 3.5f);
            Particle p = new Particle();
            p.x = x;
            p.y = y;
            p.vx = (float) Math.cos(a) * speed;
            p.vy = (float) Math.sin(a) * speed;
            p.size = s * (0.28f + random.nextFloat() * 0.14f);
            p.rotation = random.nextFloat() * 360f;
            p.spin = (random.nextFloat() - 0.5f) * 540f;
            p.maxLife = p.life = 0.45f + random.nextFloat() * 0.2f;
            add(p);
        }
    }

    private void spawnTrail(float x, float y, float s) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Particle p = new Particle();
        p.x = x + (random.nextFloat() - 0.5f) * s * 0.5f;
        p.y = y + (random.nextFloat() - 0.5f) * s * 0.5f;
        p.vx = (random.nextFloat() - 0.5f) * s * 1.5f;
        p.vy = (random.nextFloat() - 0.2f) * s * 1.5f;
        p.size = s * (0.18f + random.nextFloat() * 0.16f);
        p.rotation = random.nextFloat() * 360f;
        p.spin = (random.nextFloat() - 0.5f) * 300f;
        p.maxLife = p.life = 0.5f + random.nextFloat() * 0.3f;
        add(p);
    }

    private void add(Particle p) {
        if (particles.size() >= MAX_PARTICLES) particles.remove(0);
        particles.add(p);
    }

    private void drawParticles(Identifier star, float dt, float alpha) {
        Iterator<Particle> it = particles.iterator();
        float drag = (float) Math.exp(-dt * 5.5f);
        while (it.hasNext()) {
            Particle p = it.next();
            p.life -= dt;
            if (p.life <= 0f) {
                it.remove();
                continue;
            }
            p.vx *= drag;
            p.vy = p.vy * drag + 30f * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.rotation += p.spin * dt;
            float t = p.life / p.maxLife;
            float scale = 0.4f + 0.6f * t;
            drawStar(star, p.x, p.y, p.size * scale, p.rotation, withAlpha(0xFFFFFFFF, t * t * 0.9f * alpha));
        }
    }

    private void drawRipples(float s, float alpha) {
        long now = System.nanoTime();
        Iterator<Ripple> it = ripples.iterator();
        while (it.hasNext()) {
            Ripple r = it.next();
            float t = (now - r.start()) / 1e9f / 0.45f;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            float eased = 1f - (1f - t) * (1f - t) * (1f - t);
            float radius = s * (0.35f + eased * 1.25f);
            Render2D.outline(r.x() - radius, r.y() - radius, radius * 2f, radius * 2f, 1.1f,
                    withAlpha(r.colour(), (1f - t) * 0.85f * alpha), radius);
        }
    }

    private static void drawStar(Identifier star, float cx, float cy, float size, float rotation, int colour) {
        if ((colour >>> 24) == 0) return;
        int[] colours = {colour, colour, colour, colour};
        float[] radii = {0f, 0f, 0f, 0f};
        Initialization.getInstance().getManager().getRenderCore().getTexturePipeline()
                .drawTexture(star, cx - size / 2f, cy - size / 2f, size, size, 0f, 0f, 1f, 1f, colours, radii, 1f, rotation);
    }

    private static int withAlpha(int colour, float alpha) {
        int a = MathHelper.clamp(Math.round(alpha * 255f), 0, 255);
        return (colour & 0x00FFFFFF) | (a << 24);
    }
}
