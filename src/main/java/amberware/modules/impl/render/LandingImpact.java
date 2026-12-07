package amberware.modules.impl.render;

import amberware.util.render.fx.FxBuffers;import amberware.events.api.EventHandler;
import amberware.events.impl.CameraPositionEvent;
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
import net.minecraft.block.BlockState;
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
import java.util.Random;
import java.util.Set;

public class LandingImpact extends ModuleStructure {
    public static LandingImpact getInstance() {
        return Instance.get(LandingImpact.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Look", "Trigger", "Targets");

    private final SelectSetting style = new SelectSetting("Style",
            "Shockwave: a glowing ring. Crater: cracks, debris and dust. Burst: a flash pillar with sparks.")
            .value("Crater", "Shockwave", "Burst").visible(() -> page.isSelected("Look"));

    private final FxColorMode color = new FxColorMode("Colour", "Theme", 0xFFF59E0B, 0xFFEF4444, () -> page.isSelected("Look"));

    private final BooleanSetting blockColour = new BooleanSetting("Block colour debris", "Debris and dust take the colour of the block you land on.")
            .setValue(true).visible(() -> page.isSelected("Look") && !style.isSelected("Shockwave"));

    private final SliderSettings size = new SliderSettings("Size", "Scales the whole effect.")
            .range(0.4f, 2.5f).setValue(1f).visible(() -> page.isSelected("Look"));

    private final SliderSettings duration = new SliderSettings("Duration", "How long the effect lasts, in seconds.")
            .range(0.4f, 3f).setValue(1.2f).visible(() -> page.isSelected("Look"));

    private final BooleanSetting glow = new BooleanSetting("Glow", "A flash of light where you land.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final SliderSettings minFall = new SliderSettings("Min fall", "Blocks you must fall before an impact shows.")
            .range(1.5f, 15f).setValue(3f).visible(() -> page.isSelected("Trigger"));

    private final BooleanSetting shake = new BooleanSetting("Screen shake", "Shakes your camera on hard landings (only your own).")
            .setValue(true).visible(() -> page.isSelected("Trigger"));

    private final SliderSettings shakeStrength = new SliderSettings("Shake strength", "How hard the camera shakes.")
            .range(0.1f, 2f).setValue(0.6f).visible(() -> page.isSelected("Trigger") && shake.isValue());

    private final ShowOn showOn = new ShowOn(new String[]{"Self", "Friends", "Players", "Mobs"}, new String[]{"Self", "Friends", "Players"}, 32f, 96f,
            () -> page.isSelected("Targets"));

    private final SliderSettings maxImpacts = new SliderSettings("Max impacts", "Cap on impacts at once.")
            .range(1, 30).setValue(10f).visible(() -> page.isSelected("Targets"));

    private static final class Debris {
        double x, y, z, vx, vy, vz;
        float spin;
        boolean resting;
    }

    private static final class Impact {
        final double x, y, z;
        final float power;
        final int tint;
        final long born = System.currentTimeMillis();
        final List<Debris> debris = new ArrayList<>();
        final float[][] cracks;
        final float seed;

        Impact(double x, double y, double z, float power, int tint, Random rng) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.power = power;
            this.tint = tint;
            this.seed = rng.nextFloat() * 100f;
            int pieces = 8 + Math.round(power * 16f);
            for (int i = 0; i < pieces; i++) {
                Debris d = new Debris();
                double a = rng.nextDouble() * Math.PI * 2, sp = (0.05 + rng.nextDouble() * 0.12) * (0.6 + power);
                d.x = x;
                d.y = y + 0.05;
                d.z = z;
                d.vx = Math.cos(a) * sp;
                d.vy = 0.12 + rng.nextDouble() * 0.2 * (0.5 + power);
                d.vz = Math.sin(a) * sp;
                d.spin = rng.nextFloat() * 6f;
                debris.add(d);
            }
            int count = 5 + Math.round(power * 5f);
            cracks = new float[count][8];
            for (int i = 0; i < count; i++) {
                float a = (float) (i * Math.PI * 2 / count + rng.nextFloat() * 0.5f);
                float len = 0.5f + rng.nextFloat() * 0.5f;
                for (int s = 0; s < 4; s++) {
                    float t = (float) s / 3f, jitter = s == 0 ? 0f : (rng.nextFloat() - 0.5f) * 0.35f;
                    cracks[i][s * 2] = (float) Math.cos(a + jitter) * len * t;
                    cracks[i][s * 2 + 1] = (float) Math.sin(a + jitter) * len * t;
                }
            }
        }
    }

    private final List<Impact> impacts = new ArrayList<>();
    private final Map<Integer, Double> peakY = new HashMap<>();
    private final Map<Integer, Boolean> grounded = new HashMap<>();
    private final Random rng = new Random();
    private final BufferAllocator allocator = new BufferAllocator(262144);
    private final Linger linger = new Linger(0.2, 0.5);
    private float shakeLeft;
    private float shakePower;

    public LandingImpact() {
        super("LandingImpact", "Shockwaves, cracks and debris when players land from a fall", ModuleCategory.RENDER);
        settings(page, style, color.mode, color.first, color.second, blockColour, size, duration, glow,
                minFall, shake, shakeStrength, showOn.who, showOn.range, maxImpacts);
    }

    @Override
    public void activate() {
        linger.enter();
    }

    @Override
    public void deactivate() {
        shakeLeft = 0f;
        linger.leave(this::draw, this::reset);
    }

    private void reset() {
        impacts.clear();
        peakY.clear();
        grounded.clear();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        reset();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;
        long lifeMs = (long) (duration.getValue() * 1000f);
        long now = System.currentTimeMillis();
        impacts.removeIf(i -> now - i.born > lifeMs * 1.6);
        for (Impact i : impacts) stepDebris(i);
        if (shakeLeft > 0f) shakeLeft = Math.max(0f, shakeLeft - 0.05f);

        Set<Integer> seen = new HashSet<>();
        Iterable<? extends Entity> pool = !showOn.wantsOthers() ? List.of(mc.player)
                : showOn.who.isSelected("Mobs") ? mc.world.getEntities() : mc.world.getPlayers();
        for (Entity entity : pool) {
            if (!(entity instanceof LivingEntity living) || !showOn.accepts(entity)) continue;
            int id = entity.getId();
            seen.add(id);
            boolean onGround = living.isOnGround();
            Boolean was = grounded.put(id, onGround);
            if (!onGround) {
                if (living.isTouchingWater() || living.isClimbing() || living.isGliding()) {
                    peakY.remove(id);
                } else {
                    peakY.merge(id, living.getY(), Math::max);
                }
                continue;
            }
            Double peak = peakY.remove(id);
            if (Boolean.FALSE.equals(was) && peak != null) {
                double drop = peak - living.getY();
                if (drop >= minFall.getValue()) spawn(living, (float) drop);
            }
        }
        peakY.keySet().retainAll(seen);
        grounded.keySet().retainAll(seen);
    }

    private void spawn(LivingEntity entity, float drop) {
        if (impacts.size() >= maxImpacts.getInt()) impacts.remove(0);
        float power = MathHelper.clamp((drop - minFall.getValue()) / 12f + 0.25f, 0.25f, 1.6f);
        BlockPos below = BlockPos.ofFloored(entity.getX(), entity.getY() - 0.2, entity.getZ());
        BlockState state = mc.world.getBlockState(below);
        int tint = 0xFF000000 | state.getMapColor(mc.world, below).color;
        if ((tint & 0xFFFFFF) == 0) tint = 0xFF8A8A8A;
        impacts.add(new Impact(entity.getX(), entity.getY() + 0.02, entity.getZ(), power, tint, rng));
        if (entity == mc.player && shake.isValue()) {
            shakeLeft = 1f;
            shakePower = power;
        }
    }

    private void stepDebris(Impact impact) {
        for (Debris d : impact.debris) {
            if (d.resting) continue;
            d.x += d.vx;
            d.y += d.vy;
            d.z += d.vz;
            d.vy -= 0.04;
            d.vx *= 0.96;
            d.vz *= 0.96;
            if (d.y <= impact.y && d.vy < 0) {
                d.y = impact.y;
                if (Math.abs(d.vy) < 0.08) {
                    d.resting = true;
                } else {
                    d.vy = -d.vy * 0.35;
                    d.vx *= 0.6;
                    d.vz *= 0.6;
                }
            }
        }
    }

    @EventHandler
    public void onCamera(CameraPositionEvent e) {
        if (shakeLeft <= 0f || mc.player == null) return;
        float k = shakeLeft * shakeLeft * shakeStrength.getValue() * (0.4f + shakePower) * 0.12f;
        float t = (System.nanoTime() % 1_000_000_000_000L) / 1.0E9f;
        e.setPos(e.getPos().add(MathHelper.sin(t * 47f) * k, MathHelper.sin(t * 59f + 1.3f) * k * 0.8f, MathHelper.sin(t * 53f + 2.1f) * k));
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        draw(e);
    }

    private void draw(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null || impacts.isEmpty()) return;
        float fade = linger.value();
        if (fade <= 0.005f) return;
        View view = View.current();
        Matrix4f m = e.getStack().peek().getPositionMatrix();
        long now = System.currentTimeMillis();
        float lifeMs = duration.getValue() * 1000f;
        String st = style.getSelected();
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);

        VertexConsumer quads = immediate.getBuffer(AmbientDraw.color(false));
        for (Impact i : impacts) {
            float t = MathHelper.clamp((now - i.born) / lifeMs, 0f, 1f);
            if (t >= 1f) continue;
            float ease = 1f - (1f - t) * (1f - t) * (1f - t);
            int c = color.get((int) i.seed);
            float maxR = (st.equals("Crater") ? 1.1f : 1.6f + i.power * 2.4f) * size.getValue() * Math.max(0.5f, i.power);
            float r = 0.2f + ease * maxR;
            float a = (1f - t) * fade;
            AmbientDraw.ring(quads, m, view.rx(i.x), view.ry(i.y), view.rz(i.z), r, (0.08f + 0.35f * (1f - t)) * size.getValue(), 48,
                    AmbientDraw.alpha(c, 0f), AmbientDraw.alpha(c, 210f * a));
            if (st.equals("Shockwave")) {
                AmbientDraw.ring(quads, m, view.rx(i.x), view.ry(i.y + 0.01), view.rz(i.z), r * 0.6f, 0.05f * size.getValue(), 40,
                        AmbientDraw.alpha(c, 140f * a), AmbientDraw.alpha(c, 0f));
            }
        }
        if (!st.equals("Shockwave")) {
            for (Impact i : impacts) {
                float t = MathHelper.clamp((now - i.born) / (lifeMs * 1.6f), 0f, 1f);
                int c = blockColour.isValue() ? i.tint : color.get((int) i.seed);
                for (Debris d : i.debris) {
                    float a = (1f - t) * fade;
                    AmbientDraw.dot(quads, m, view.rx(d.x), view.ry(d.y + 0.03), view.rz(d.z), view.right, view.up,
                            0.045f * size.getValue(), AmbientDraw.alpha(c, 255f * a));
                }
            }
        }
        if (st.equals("Burst")) {
            for (Impact i : impacts) {
                float t = MathHelper.clamp((now - i.born) / lifeMs, 0f, 1f);
                if (t >= 1f) continue;
                int c = color.get((int) i.seed);
                float h = (1.2f + i.power * 2f) * size.getValue() * (0.4f + 0.6f * (1f - (1f - t) * (1f - t)));
                float w = 0.25f * size.getValue() * (1f - t * 0.7f);
                AmbientDraw.ribbon(quads, m, view.rx(i.x), view.ry(i.y), view.rz(i.z), view.rx(i.x), view.ry(i.y + h), view.rz(i.z),
                        w, w * 0.2f, AmbientDraw.alpha(AmbientDraw.whiten(c, 0.4f), 200f * (1f - t) * fade), AmbientDraw.alpha(c, 0f));
            }
        }
        if (st.equals("Crater")) {
            VertexConsumer lines = immediate.getBuffer(AmbientDraw.lines(false));
            for (Impact i : impacts) {
                float t = MathHelper.clamp((now - i.born) / (lifeMs * 1.6f), 0f, 1f);
                float grow = MathHelper.clamp((now - i.born) / 180f, 0f, 1f);
                float reach = (1.2f + i.power * 1.6f) * size.getValue() * grow;
                int c = AmbientDraw.alpha(AmbientDraw.whiten(color.get((int) i.seed), 0.2f), 255f * (1f - t) * fade);
                for (float[] crack : i.cracks) {
                    for (int s = 0; s < 3; s++) {
                        AmbientDraw.line(lines, m, view.rx(i.x + crack[s * 2] * reach), view.ry(i.y + 0.005), view.rz(i.z + crack[s * 2 + 1] * reach),
                                view.rx(i.x + crack[s * 2 + 2] * reach), view.ry(i.y + 0.005), view.rz(i.z + crack[s * 2 + 3] * reach),
                                c, AmbientDraw.fade(c, 1f - (s + 1) / 4f));
                    }
                }
            }
        }
        VertexConsumer glowBuf = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.GLOW));
        for (Impact i : impacts) {
            float t = MathHelper.clamp((now - i.born) / lifeMs, 0f, 1f);
            if (t >= 1f) continue;
            int c = color.get((int) i.seed);
            if (glow.isValue()) {
                float flash = (float) Math.exp(-t * 6f);
                AmbientDraw.ground(glowBuf, m, view.rx(i.x), view.ry(i.y + 0.01), view.rz(i.z), (1.2f + i.power) * size.getValue(),
                        (1.2f + i.power) * size.getValue(), 0f, AmbientDraw.alpha(c, 160f * flash * fade));
            }
            if (!st.equals("Shockwave")) {
                int dust = blockColour.isValue() ? i.tint : c;
                for (int k = 0; k < 6; k++) {
                    double a = k * Math.PI / 3 + i.seed;
                    float out = (0.3f + t * 1.4f) * size.getValue() * Math.max(0.6f, i.power);
                    AmbientDraw.sprite(glowBuf, m, view.rx(i.x + Math.cos(a) * out), view.ry(i.y + 0.15 + t * 0.4), view.rz(i.z + Math.sin(a) * out),
                            view.right, view.up, (0.25f + t * 0.6f) * size.getValue(), AmbientDraw.alpha(dust, 90f * (1f - t) * fade));
                }
            }
        }
        immediate.draw();
    }
}
