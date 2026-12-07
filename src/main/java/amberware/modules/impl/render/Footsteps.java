package amberware.modules.impl.render;

import amberware.util.render.fx.FxBuffers;import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.ambientfx.AmbientDraw;
import amberware.modules.impl.render.ambientfx.Linger;
import amberware.modules.impl.render.ambientfx.ShowOn;
import amberware.modules.impl.render.ambientfx.View;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Footsteps extends ModuleStructure {
    public static Footsteps getInstance() {
        return Instance.get(Footsteps.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Look", "Steps", "Targets");

    private final SelectSetting style = new SelectSetting("Style",
            "Prints: glowing foot shapes. Runes: small turning magic circles. Embers: sparks rising from each step.")
            .value("Prints", "Runes", "Embers").visible(() -> page.isSelected("Look"));

    private final FxColorMode color = new FxColorMode("Colour", "Theme", 0xFF60A5FA, 0xFFA78BFA, () -> page.isSelected("Look"));

    private final SliderSettings size = new SliderSettings("Size", "Size of every footprint.")
            .range(0.5f, 2.5f).setValue(1f).visible(() -> page.isSelected("Look"));

    private final BooleanSetting glow = new BooleanSetting("Glow", "Soft light pooled around each step.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final SliderSettings spacing = new SliderSettings("Spacing", "Blocks walked between two footprints.")
            .range(0.3f, 2f).setValue(0.65f).visible(() -> page.isSelected("Steps"));

    private final SliderSettings lifetime = new SliderSettings("Lifetime", "Seconds a footprint stays before fading out.")
            .range(1f, 15f).setValue(5f).visible(() -> page.isSelected("Steps"));

    private final BooleanSetting sprintOnly = new BooleanSetting("Only while sprinting", "Leave prints only when running.")
            .setValue(false).visible(() -> page.isSelected("Steps"));

    private final ShowOn showOn = new ShowOn(new String[]{"Self", "Friends", "Players", "Mobs"}, new String[]{"Self", "Friends"}, 24f, 64f,
            () -> page.isSelected("Targets"));

    private final SliderSettings maxPrints = new SliderSettings("Max footprints", "Cap on prints on screen. Lower it for more FPS.")
            .range(20, 600).setValue(200f).visible(() -> page.isSelected("Targets"));

    private record Print(double x, double y, double z, float yaw, boolean left, long born, int color, float seed) {}

    private static final class Walker {
        Vec3d last;
        double travelled;
        boolean left;
    }

    private final List<Print> prints = new ArrayList<>();
    private final Map<Integer, Walker> walkers = new HashMap<>();
    private final BufferAllocator allocator = new BufferAllocator(262144);
    private final Linger linger = new Linger();
    private int stepIndex;

    public Footsteps() {
        super("Footsteps", "Glowing footprints, runes or embers where players walk", ModuleCategory.RENDER);
        settings(page, style, color.mode, color.first, color.second, size, glow, spacing, lifetime, sprintOnly,
                showOn.who, showOn.range, maxPrints);
    }

    @Override
    public void activate() {
        linger.enter();
    }

    @Override
    public void deactivate() {
        linger.leave(this::draw, this::reset);
    }

    private void reset() {
        prints.clear();
        walkers.clear();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        reset();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        long life = (long) (lifetime.getValue() * 1000f);
        prints.removeIf(p -> now - p.born > life);

        Set<Integer> seen = new HashSet<>();
        Iterable<? extends Entity> pool = !showOn.wantsOthers() ? List.of(mc.player)
                : showOn.who.isSelected("Mobs") ? mc.world.getEntities() : mc.world.getPlayers();
        for (Entity entity : pool) {
            if (!(entity instanceof LivingEntity living) || !showOn.accepts(entity)) continue;
            seen.add(entity.getId());
            Walker w = walkers.computeIfAbsent(entity.getId(), id -> new Walker());
            Vec3d at = entity.getEntityPos();
            if (w.last == null) {
                w.last = at;
                continue;
            }
            Vec3d move = at.subtract(w.last);
            w.last = at;
            if (!living.isOnGround() || living.isTouchingWater() || move.horizontalLengthSquared() < 1.0E-5) continue;
            if (sprintOnly.isValue() && !living.isSprinting()) continue;
            w.travelled += move.horizontalLength();
            if (w.travelled < spacing.getValue()) continue;
            w.travelled = 0;
            w.left = !w.left;
            place(living, move, w.left, now);
        }
        walkers.keySet().retainAll(seen);
        while (prints.size() > maxPrints.getInt()) prints.remove(0);
    }

    private void place(LivingEntity entity, Vec3d move, boolean left, long now) {
        float yaw = (float) Math.atan2(move.z, move.x) - MathHelper.HALF_PI;
        double side = (left ? 1 : -1) * 0.14 * Math.max(0.6, entity.getWidth() / 0.6);
        double sx = Math.cos(yaw) * side;
        double sz = Math.sin(yaw) * side;
        double x = entity.getX() + sx, z = entity.getZ() + sz;
        BlockPos below = BlockPos.ofFloored(x, entity.getY() - 0.2, z);
        if (mc.world.getBlockState(below).isAir()) return;
        prints.add(new Print(x, entity.getY() + 0.015, z, yaw, left, now, color.get(stepIndex++ * 9), (float) Math.random()));
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        draw(e);
    }

    private void draw(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null || prints.isEmpty()) return;
        float fade = linger.value();
        if (fade <= 0.005f) return;
        View view = View.current();
        Matrix4f m = e.getStack().peek().getPositionMatrix();
        long now = System.currentTimeMillis();
        float lifeMs = lifetime.getValue() * 1000f;
        float s = size.getValue();
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);

        if (glow.isValue()) {
            VertexConsumer buf = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.GLOW));
            for (Print p : prints) {
                float a = alpha(p, now, lifeMs) * fade;
                AmbientDraw.ground(buf, m, view.rx(p.x), view.ry(p.y), view.rz(p.z), 0.3f * s, 0.38f * s, p.yaw, AmbientDraw.alpha(p.color, 70f * a));
            }
        }
        switch (style.getSelected()) {
            case "Runes" -> runes(immediate, m, view, now, lifeMs, s, fade);
            case "Embers" -> embers(immediate, m, view, now, lifeMs, s, fade);
            default -> feet(immediate, m, view, now, lifeMs, s, fade);
        }
        immediate.draw();
    }

    private static float alpha(Print p, long now, float lifeMs) {
        float age = (now - p.born) / lifeMs;
        float in = MathHelper.clamp((now - p.born) / 150f, 0f, 1f);
        float out = age < 0.6f ? 1f : 1f - (age - 0.6f) / 0.4f;
        return MathHelper.clamp(Math.min(in, out), 0f, 1f);
    }

    private void feet(VertexConsumerProvider.Immediate immediate, Matrix4f m, View view, long now, float lifeMs, float s, float fade) {
        VertexConsumer buf = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.CIRCLE));
        for (Print p : prints) {
            float a = alpha(p, now, lifeMs) * fade;
            if (a <= 0.005f) continue;
            int c = AmbientDraw.alpha(AmbientDraw.whiten(p.color, 0.25f), 210f * a);
            float mirror = p.left ? -1f : 1f;
            blob(buf, m, view, p, 0f, -0.1f * s, 0.055f * s, 0.07f * s, c);
            blob(buf, m, view, p, 0.012f * mirror * s, 0.04f * s, 0.07f * s, 0.085f * s, c);
            for (int t = 0; t < 4; t++) {
                float tx = (0.045f - t * 0.028f) * mirror * s;
                float tz = (0.155f - Math.abs(t - 0.8f) * 0.012f) * s;
                float r = (0.022f - t * 0.003f) * s;
                blob(buf, m, view, p, tx, tz, r, r, c);
            }
        }
    }

    private static void blob(VertexConsumer buf, Matrix4f m, View view, Print p, float across, float along, float halfW, float halfL, int c) {
        float cos = (float) Math.cos(p.yaw), sin = (float) Math.sin(p.yaw);
        float dx = cos * across - sin * along, dz = sin * across + cos * along;
        AmbientDraw.ground(buf, m, view.rx(p.x + dx), view.ry(p.y), view.rz(p.z + dz), halfW, halfL, p.yaw, c);
    }

    private void runes(VertexConsumerProvider.Immediate immediate, Matrix4f m, View view, long now, float lifeMs, float s, float fade) {
        VertexConsumer ring = immediate.getBuffer(AmbientDraw.color(false));
        for (Print p : prints) {
            float a = alpha(p, now, lifeMs) * fade;
            if (a <= 0.005f) continue;
            float r = 0.19f * s * (0.85f + 0.15f * MathHelper.clamp((now - p.born) / 300f, 0f, 1f));
            AmbientDraw.ring(ring, m, view.rx(p.x), view.ry(p.y), view.rz(p.z), r, 0.018f * s, 28,
                    AmbientDraw.alpha(p.color, 230f * a), AmbientDraw.alpha(p.color, 120f * a));
            AmbientDraw.ring(ring, m, view.rx(p.x), view.ry(p.y), view.rz(p.z), r * 0.62f, 0.01f * s, 20,
                    AmbientDraw.alpha(p.color, 150f * a), AmbientDraw.alpha(p.color, 60f * a));
        }
        VertexConsumer lines = immediate.getBuffer(AmbientDraw.lines(false));
        for (Print p : prints) {
            float a = alpha(p, now, lifeMs) * fade;
            if (a <= 0.005f) continue;
            float r = 0.19f * s;
            float spin = (now - p.born) / 1000f * (p.left ? 0.9f : -0.9f) + p.seed * 6f;
            int c = AmbientDraw.alpha(AmbientDraw.whiten(p.color, 0.3f), 230f * a);
            for (int k = 0; k < 3; k++) {
                double a0 = spin + k * Math.PI * 2 / 3, a1 = spin + (k + 1) * Math.PI * 2 / 3;
                AmbientDraw.line(lines, m, view.rx(p.x + Math.cos(a0) * r * 0.95), view.ry(p.y), view.rz(p.z + Math.sin(a0) * r * 0.95),
                        view.rx(p.x + Math.cos(a1) * r * 0.95), view.ry(p.y), view.rz(p.z + Math.sin(a1) * r * 0.95), c, c);
                double b0 = -spin + Math.PI / 3 + k * Math.PI * 2 / 3, b1 = -spin + Math.PI / 3 + (k + 1) * Math.PI * 2 / 3;
                AmbientDraw.line(lines, m, view.rx(p.x + Math.cos(b0) * r * 0.62), view.ry(p.y), view.rz(p.z + Math.sin(b0) * r * 0.62),
                        view.rx(p.x + Math.cos(b1) * r * 0.62), view.ry(p.y), view.rz(p.z + Math.sin(b1) * r * 0.62),
                        AmbientDraw.fade(c, 0.6f), AmbientDraw.fade(c, 0.6f));
            }
        }
    }

    private void embers(VertexConsumerProvider.Immediate immediate, Matrix4f m, View view, long now, float lifeMs, float s, float fade) {
        VertexConsumer bed = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.CIRCLE));
        for (Print p : prints) {
            float a = alpha(p, now, lifeMs) * fade;
            AmbientDraw.ground(bed, m, view.rx(p.x), view.ry(p.y), view.rz(p.z), 0.09f * s, 0.13f * s, p.yaw,
                    AmbientDraw.alpha(AmbientDraw.whiten(p.color, 0.4f), 180f * a));
        }
        VertexConsumer sparks = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.SPARKLE));
        for (Print p : prints) {
            float a = alpha(p, now, lifeMs) * fade;
            if (a <= 0.005f) continue;
            float age = (now - p.born) / 1000f;
            for (int k = 0; k < 5; k++) {
                float seed = p.seed * 31f + k * 7.13f;
                float cycle = (age * (0.6f + (k % 3) * 0.2f) + seed) % 1.6f;
                float rise = cycle * 0.5f * s;
                float drift = MathHelper.sin(seed + age * 2f) * 0.06f * s;
                double x = p.x + MathHelper.cos(seed) * 0.08 * s + drift, z = p.z + MathHelper.sin(seed) * 0.08 * s;
                float flick = 0.5f + 0.5f * MathHelper.sin(age * 11f + seed * 3f);
                float k01 = 1f - cycle / 1.6f;
                AmbientDraw.sprite(sparks, m, view.rx(x), view.ry(p.y + rise), view.rz(z), view.right, view.up, 0.035f * s,
                        AmbientDraw.alpha(AmbientDraw.whiten(p.color, 0.3f), 255f * a * k01 * flick));
            }
        }
    }
}
