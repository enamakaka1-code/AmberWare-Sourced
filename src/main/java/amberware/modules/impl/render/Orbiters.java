package amberware.modules.impl.render;

import amberware.util.render.fx.FxBuffers;import amberware.events.api.EventHandler;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.combat.Aura;
import amberware.modules.impl.render.ambientfx.AmbientDraw;
import amberware.modules.impl.render.ambientfx.Linger;
import amberware.modules.impl.render.ambientfx.Shapes;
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
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Orbiters extends ModuleStructure {
    public static Orbiters getInstance() {
        return Instance.get(Orbiters.class);
    }

    private static final int TAIL_STEPS = 14;

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Orbit", "Look", "Targets");

    private final SliderSettings rings = new SliderSettings("Rings", "How many orbit rings.")
            .range(1, 4).setValue(2f).visible(() -> page.isSelected("Orbit"));

    private final SliderSettings perRing = new SliderSettings("Per ring", "How many orbiters on every ring.")
            .range(1, 8).setValue(3f).visible(() -> page.isSelected("Orbit"));

    private final SliderSettings radius = new SliderSettings("Radius", "Distance from the centre of the entity.")
            .range(0.4f, 3f).setValue(0.9f).visible(() -> page.isSelected("Orbit"));

    private final SliderSettings speed = new SliderSettings("Speed", "How fast they circle.")
            .range(0f, 4f).setValue(1.2f).visible(() -> page.isSelected("Orbit"));

    private final SliderSettings tilt = new SliderSettings("Tilt", "How far rings lean away from flat, in degrees.")
            .range(0f, 80f).setValue(35f).visible(() -> page.isSelected("Orbit"));

    private final SliderSettings wobble = new SliderSettings("Wobble", "Rings breathe in and out and bob up and down.")
            .range(0f, 1f).setValue(0.35f).visible(() -> page.isSelected("Orbit"));

    private final SliderSettings heightFrac = new SliderSettings("Height", "Where on the body the rings sit (0 = feet, 1 = head).")
            .range(0f, 1.1f).setValue(0.55f).visible(() -> page.isSelected("Orbit"));

    private final SelectSetting shape = new SelectSetting("Shape", "What orbits.")
            .value("Orb", "Star", "Cube", "Diamond").visible(() -> page.isSelected("Look"));

    private final FxColorMode color = new FxColorMode("Colour", "Gradient", 0xFFF472B6, 0xFF60A5FA, () -> page.isSelected("Look"));

    private final SliderSettings size = new SliderSettings("Size", "Size of each orbiter.")
            .range(0.3f, 2.5f).setValue(1f).visible(() -> page.isSelected("Look"));

    private final SliderSettings tail = new SliderSettings("Tail length", "Length of the trail behind each orbiter. 0 = no tail.")
            .range(0f, 1f).setValue(0.45f).visible(() -> page.isSelected("Look"));

    private final BooleanSetting glow = new BooleanSetting("Glow", "Soft halo around every orbiter.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final BooleanSetting throughWalls = new BooleanSetting("Through walls", "Stay visible behind blocks.")
            .setValue(false).visible(() -> page.isSelected("Look"));

    private final ShowOn showOn = new ShowOn(new String[]{"Self", "Friends", "Players", "Mobs"}, new String[]{"Self"}, 24f, 64f,
            () -> page.isSelected("Targets"));

    private final BooleanSetting auraTarget = new BooleanSetting("Aura target", "Also orbit whatever Aura is attacking.")
            .setValue(true).visible(() -> page.isSelected("Targets"));

    private final BooleanSetting hideFirstPerson = new BooleanSetting("Hide own in first person", "Don't draw your own orbiters in first person.")
            .setValue(true).visible(() -> page.isSelected("Targets"));

    private final SliderSettings maxEntities = new SliderSettings("Max entities", "Most entities that get orbiters at once.")
            .range(1, 40).setValue(10f).visible(() -> page.isSelected("Targets"));

    private final Map<Integer, Float> fades = new HashMap<>();
    private final BufferAllocator allocator = new BufferAllocator(262144);
    private final Linger linger = new Linger();
    private long lastFrame = System.nanoTime();

    public Orbiters() {
        super("Orbiters", "Glowing orbs, stars or gems orbit you and others on tilted rings", ModuleCategory.RENDER);
        settings(page, rings, perRing, radius, speed, tilt, wobble, heightFrac, shape, color.mode, color.first, color.second,
                size, tail, glow, throughWalls, showOn.who, showOn.range, auraTarget, hideFirstPerson, maxEntities);
    }

    @Override
    public void activate() {
        linger.enter();
    }

    @Override
    public void deactivate() {
        linger.leave(this::draw, fades::clear);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        fades.clear();
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        draw(e);
    }

    private List<LivingEntity> wanted() {
        List<LivingEntity> out = new ArrayList<>();
        if (showOn.accepts(mc.player)) out.add(mc.player);
        if (showOn.wantsOthers()) {
            for (Entity e : showOn.who.isSelected("Mobs") ? mc.world.getEntities() : mc.world.getPlayers()) {
                if (e != mc.player && e instanceof LivingEntity living && living.isAlive() && showOn.accepts(e)) out.add(living);
            }
        }
        if (auraTarget.isValue()) {
            Aura aura = Aura.getInstance();
            LivingEntity t = Aura.target;
            if (aura != null && aura.isState() && t != null && t.isAlive() && !out.contains(t)) out.add(t);
        }
        out.sort((a, b) -> Double.compare(a.squaredDistanceTo(mc.player), b.squaredDistanceTo(mc.player)));
        return out.size() > maxEntities.getInt() ? out.subList(0, maxEntities.getInt()) : out;
    }

    private void draw(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null) return;
        float fade = linger.value();
        if (fade <= 0.005f) return;
        long nano = System.nanoTime();
        float dt = MathHelper.clamp((nano - lastFrame) / 1.0E9f, 0f, 0.1f);
        lastFrame = nano;
        float pt = e.getPartialTicks();

        List<LivingEntity> targets = wanted();
        Set<Integer> live = new HashSet<>();
        for (LivingEntity t : targets) {
            live.add(t.getId());
            fades.merge(t.getId(), dt * 3f, (a, b) -> Math.min(1f, a + b));
        }
        List<LivingEntity> drawn = new ArrayList<>(targets);
        for (Map.Entry<Integer, Float> f : fades.entrySet()) {
            if (live.contains(f.getKey())) continue;
            f.setValue(f.getValue() - dt * 3f);
            if (mc.world.getEntityById(f.getKey()) instanceof LivingEntity gone && f.getValue() > 0f) drawn.add(gone);
        }
        fades.values().removeIf(v -> v <= 0f);
        if (drawn.isEmpty()) return;

        boolean hideOwn = hideFirstPerson.isValue() && mc.options.getPerspective().isFirstPerson();
        View view = View.current();
        Matrix4f m = e.getStack().peek().getPositionMatrix();
        float time = (System.currentTimeMillis() % 10_000_000L) / 1000f;
        boolean xray = throughWalls.isValue();
        int ringCount = rings.getInt(), count = perRing.getInt();
        List<float[]> orbs = new ArrayList<>();
        for (LivingEntity t : drawn) {
            if (hideOwn && t == mc.player) continue;
            float k = fades.getOrDefault(t.getId(), 0f) * fade;
            if (k <= 0.005f) continue;
            Vec3d c = t.getLerpedPos(pt).add(0, t.getHeight() * heightFrac.getValue(), 0);
            float scale = Math.max(0.6f, t.getWidth() / 0.6f);
            for (int ring = 0; ring < ringCount; ring++) {
                for (int i = 0; i < count; i++) {
                    Vector3f p = orbit(ring, ringCount, i, count, time, scale);
                    orbs.add(new float[]{(float) (c.x - view.cam.x), (float) (c.y - view.cam.y), (float) (c.z - view.cam.z),
                            p.x, p.y, p.z, ring, i, k, scale});
                }
            }
        }
        if (orbs.isEmpty()) return;

        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        float tailSeconds = tail.getValue() * 0.6f;
        if (tailSeconds > 0.01f) {
            VertexConsumer buf = immediate.getBuffer(AmbientDraw.color(xray));
            for (float[] o : orbs) drawTail(buf, m, o, time, tailSeconds, ringCount, count);
        }
        String sh = shape.getSelected();
        float s = size.getValue();
        switch (sh) {
            case "Cube", "Diamond" -> {
                Shapes.Shape geo = Shapes.byName(sh);
                VertexConsumer fill = immediate.getBuffer(AmbientDraw.color(xray));
                for (float[] o : orbs) geo.fill(fill, shapeMatrix(m, o, time), 0.05f * s * o[9], AmbientDraw.alpha(colorOf(o), 70f * o[8]));
                VertexConsumer lines = immediate.getBuffer(AmbientDraw.lines(xray));
                for (float[] o : orbs) geo.edges(lines, shapeMatrix(m, o, time), 0.05f * s * o[9], AmbientDraw.alpha(AmbientDraw.whiten(colorOf(o), 0.3f), 255f * o[8]));
            }
            case "Star" -> {
                VertexConsumer buf = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.STAR, xray));
                for (float[] o : orbs) {
                    AmbientDraw.spriteRolled(buf, m, o[0] + o[3], o[1] + o[4], o[2] + o[5], view.right, view.up, 0.09f * s * o[9],
                            time * 2.5f + o[6] + o[7], AmbientDraw.alpha(AmbientDraw.whiten(colorOf(o), 0.35f), 255f * o[8]));
                }
            }
            default -> {
                VertexConsumer buf = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.CIRCLE, xray));
                for (float[] o : orbs) {
                    AmbientDraw.sprite(buf, m, o[0] + o[3], o[1] + o[4], o[2] + o[5], view.right, view.up, 0.045f * s * o[9],
                            AmbientDraw.alpha(AmbientDraw.whiten(colorOf(o), 0.5f), 255f * o[8]));
                }
            }
        }
        if (glow.isValue()) {
            VertexConsumer buf = immediate.getBuffer(AmbientDraw.tex(AmbientDraw.GLOW, xray));
            for (float[] o : orbs) {
                AmbientDraw.sprite(buf, m, o[0] + o[3], o[1] + o[4], o[2] + o[5], view.right, view.up, 0.28f * s * o[9],
                        AmbientDraw.alpha(colorOf(o), 75f * o[8]));
            }
        }
        immediate.draw();
    }

    private int colorOf(float[] o) {
        return color.get((int) (o[6] * 40 + o[7] * 13));
    }

    private Matrix4f shapeMatrix(Matrix4f base, float[] o, float time) {
        return new Matrix4f(base).translate(o[0] + o[3], o[1] + o[4], o[2] + o[5]).rotateXYZ(time * 1.7f + o[7], time * 2.3f + o[6], 0f);
    }

    private Vector3f orbit(int ring, int ringCount, int i, int count, float time, float scale) {
        float dir = ring % 2 == 0 ? 1f : -1f;
        float theta = time * speed.getValue() * (1f + ring * 0.18f) * dir + (float) i / count * MathHelper.TAU + ring * 0.7f;
        float wob = wobble.getValue();
        float r = radius.getValue() * scale * (1f + (ring - (ringCount - 1) * 0.5f) * 0.12f) * (1f + 0.12f * wob * MathHelper.sin(theta * 3f + time));
        Vector3f p = new Vector3f(MathHelper.cos(theta) * r, 0.08f * wob * MathHelper.sin(theta * 2f + time * 1.3f), MathHelper.sin(theta) * r);
        float lean = (float) Math.toRadians(tilt.getValue()) * (ring % 2 == 0 ? 1f : -1f) * (0.6f + 0.4f * (ring + 1f) / ringCount);
        float spin = ring * MathHelper.PI / ringCount + time * 0.15f;
        return p.rotateX(lean).rotateY(spin);
    }

    private void drawTail(VertexConsumer buf, Matrix4f m, float[] o, float time, float seconds, int ringCount, int count) {
        int ring = (int) o[6], i = (int) o[7];
        float step = seconds / TAIL_STEPS;
        Vector3f prev = new Vector3f(o[3], o[4], o[5]);
        int c = colorOf(o);
        float w = 0.028f * size.getValue() * o[9];
        for (int s = 1; s <= TAIL_STEPS; s++) {
            Vector3f cur = orbit(ring, ringCount, i, count, time - step * s, o[9]);
            float k0 = 1f - (float) (s - 1) / TAIL_STEPS, k1 = 1f - (float) s / TAIL_STEPS;
            AmbientDraw.ribbon(buf, m, o[0] + prev.x, o[1] + prev.y, o[2] + prev.z, o[0] + cur.x, o[1] + cur.y, o[2] + cur.z,
                    w * k0, w * k1, AmbientDraw.alpha(c, 160f * o[8] * k0 * k0), AmbientDraw.alpha(c, 160f * o[8] * k1 * k1));
            prev = cur;
        }
    }
}
