package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.ambientfx.Linger;
import amberware.modules.impl.render.ambientfx.ShowOn;
import amberware.modules.impl.render.trails.TrailDash;
import amberware.modules.impl.render.trails.TrailParticle;
import amberware.modules.impl.render.trails.TrailPath;
import amberware.modules.impl.render.trails.TrailRenderer;
import amberware.modules.impl.render.trails.TrailTextures;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class Trails extends ModuleStructure {
    public static Trails getInstance() {
        return Instance.get(Trails.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Look", "Motion", "Targets");

    private final SelectSetting style = new SelectSetting("Style",
            "Ribbon: a smooth band of light. Comet: sparkles streaming off a glowing head. Dashes: animated cube sprites. Pixels: falling squares.")
            .value("Ribbon", "Comet", "Dashes", "Pixels").visible(() -> page.isSelected("Look"));

    private final FxColorMode color = new FxColorMode("Colour", "Gradient", 0xFF7C3AED, 0xFF22D3EE, () -> page.isSelected("Look"));

    private final BooleanSetting randomHue = new BooleanSetting("Random colours", "Every particle gets its own random hue.")
            .setValue(false).visible(() -> page.isSelected("Look") && !style.isSelected("Ribbon"));

    private final SliderSettings size = new SliderSettings("Size", "Width of the ribbon or size of each particle.")
            .range(0.4f, 2.5f).setValue(1f).visible(() -> page.isSelected("Look"));

    private final SelectSetting orientation = new SelectSetting("Orientation",
            "Motion: dashes lie along your movement. Camera: dashes always face you.")
            .value("Motion", "Camera").visible(() -> page.isSelected("Look") && style.isSelected("Dashes"));

    private final BooleanSetting glow = new BooleanSetting("Glow", "A soft halo around the trail.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final BooleanSetting hideFirstPerson = new BooleanSetting("Hide own in first person", "Only show your own trail from third person.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final SliderSettings length = new SliderSettings("Length", "How long the trail lasts, in seconds.")
            .range(0.2f, 2.5f).setValue(0.8f).visible(() -> page.isSelected("Motion"));

    private final SliderSettings density = new SliderSettings("Density", "How many particles spawn while moving.")
            .range(0.25f, 3f).setValue(1f).visible(() -> page.isSelected("Motion") && !style.isSelected("Ribbon"));

    private final SliderSettings follow = new SliderSettings("Follow speed",
            "How quickly dashes catch up with the player. Lower = longer streaks.")
            .range(0.1f, 0.5f).setValue(0.2f).visible(() -> page.isSelected("Motion") && style.isSelected("Dashes"));

    private final BooleanSetting flowSmoothing = new BooleanSetting("Flow smoothing", "Dashes borrow motion from the next one for a smoother stream.")
            .setValue(false).visible(() -> page.isSelected("Motion") && style.isSelected("Dashes"));

    private final SliderSettings gravity = new SliderSettings("Gravity", "How fast pixels and comet sparks fall.")
            .range(0f, 1f).setValue(0.3f).visible(() -> page.isSelected("Motion") && (style.isSelected("Pixels") || style.isSelected("Comet")));

    private final ShowOn showOn = new ShowOn(new String[]{"Self", "Friends", "Players", "Mobs"}, new String[]{"Self"}, 32f, 96f,
            () -> page.isSelected("Targets"));

    private final SliderSettings maxParticles = new SliderSettings("Max particles", "Cap on live particles. Lower it for more FPS.")
            .range(100, 3000).setValue(1200f).visible(() -> page.isSelected("Targets"));

    private final List<TrailDash> dashes = new ArrayList<>();
    private final List<TrailDash> visibleDashes = new ArrayList<>();
    private final List<TrailParticle> particles = new ArrayList<>();
    private final Map<Integer, TrailPath> paths = new HashMap<>();
    private final Map<Integer, double[]> anchors = new HashMap<>();
    private final Map<Integer, Vec3d> lastPos = new HashMap<>();
    private final List<Entity> movingHeads = new ArrayList<>();
    private final Random rng = new Random();
    private final TrailRenderer renderer = new TrailRenderer();
    private final Linger linger = new Linger();
    private int spawned;

    public Trails() {
        super("Trails", "Ribbons, comets, dashes or pixels stream behind moving players", ModuleCategory.RENDER);
        settings(page, style, color.mode, color.first, color.second, randomHue, size, orientation, glow, hideFirstPerson,
                length, density, follow, flowSmoothing, gravity, showOn.who, showOn.range, maxParticles);
    }

    @Override
    public void activate() {
        linger.enter();
    }

    @Override
    public void deactivate() {
        linger.leave(this::draw, this::reset);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        reset();
    }

    private void reset() {
        dashes.clear();
        visibleDashes.clear();
        particles.clear();
        paths.clear();
        anchors.clear();
        lastPos.clear();
        movingHeads.clear();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        long maxAge = (long) (length.getValue() * 1000f);

        for (TrailDash dash : dashes) dash.tickAlpha(now);
        dashes.removeIf(TrailDash::isDead);
        particles.forEach(TrailParticle::tick);
        particles.removeIf(TrailParticle::dead);
        paths.values().forEach(p -> p.expire(now, maxAge));
        paths.values().removeIf(p -> p.samples.isEmpty() && now - p.lastSeen > 1000L);

        visibleDashes.clear();
        for (TrailDash dash : dashes) if (dash.alphaAnim > 0.05f) visibleDashes.add(dash);
        float pitch = mc.gameRenderer.getCamera().getPitch();
        boolean smooth = flowSmoothing.isValue();
        for (int i = 0; i < visibleDashes.size(); i++) {
            TrailDash cur = visibleDashes.get(i);
            TrailDash next = smooth && i + 1 < visibleDashes.size() ? visibleDashes.get(i + 1) : null;
            if (next != null && next.entityId != cur.entityId) next = null;
            cur.move(next, pitch);
        }

        movingHeads.clear();
        Set<Integer> seen = new HashSet<>();
        for (Entity entity : candidates()) {
            if (!(entity instanceof LivingEntity living) || !showOn.accepts(entity)) continue;
            seen.add(entity.getId());
            Vec3d was = lastPos.put(entity.getId(), entity.getEntityPos());
            Vec3d delta = was == null ? Vec3d.ZERO : entity.getEntityPos().subtract(was);
            boolean moving = delta.horizontalLengthSquared() > 0.0016 || Math.abs(delta.y) > 0.08;
            switch (style.getSelected()) {
                case "Ribbon" -> paths.computeIfAbsent(entity.getId(), id -> new TrailPath()).sample(entity, now, maxAge, 120);
                case "Dashes" -> spawnDashes(living);
                default -> {
                    if (moving) spawnParticles(living, delta);
                }
            }
            if (moving) movingHeads.add(entity);
        }
        anchors.keySet().retainAll(seen);
        lastPos.keySet().retainAll(seen);
    }

    private Iterable<? extends Entity> candidates() {
        if (!showOn.wantsOthers()) return List.of(mc.player);
        if (!showOn.who.isSelected("Mobs")) return mc.world.getPlayers();
        return mc.world.getEntities();
    }

    private int nextColor(int index) {
        return randomHue.isValue() ? FxColor.hsb(rng.nextFloat(), 0.85f, 1f) : color.get(index);
    }

    private void spawnDashes(LivingEntity entity) {
        double[] anchor = anchors.get(entity.getId());
        if (anchor == null) {
            anchors.put(entity.getId(), new double[]{entity.getX(), entity.getY(), entity.getZ()});
            return;
        }
        double lx = anchor[0], ly = anchor[1], lz = anchor[2];
        double lerp = follow.getValue();
        anchor[0] = MathHelper.lerp(lerp, anchor[0], entity.getX());
        anchor[1] = MathHelper.lerp(lerp, anchor[1], entity.getY());
        anchor[2] = MathHelper.lerp(lerp, anchor[2], entity.getZ());
        double dx = entity.getX() - lx, dy = entity.getY() - ly, dz = entity.getZ() - lz;
        if (dx * dx + dz * dz < 0.0064 || dashes.size() >= maxParticles.getInt()) return;
        double speed = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int count = (int) MathHelper.clamp((float) (speed / 0.4f * density.getValue()), 1f, 16f);
        for (int i = 0; i < count; i++) {
            int life = (int) ((550 + rng.nextInt(300)) * length.getValue() / 0.8f);
            dashes.add(new TrailDash(entity, 0.04f, (float) i / count, life, nextColor(spawned++ * 7),
                    TrailTextures.pick(rng, life), mc.gameRenderer.getCamera().getPitch()));
        }
    }

    private void spawnParticles(LivingEntity entity, Vec3d delta) {
        boolean comet = style.isSelected("Comet");
        int count = Math.max(1, Math.round((comet ? 3f : 2f) * density.getValue()));
        int life = Math.max(4, Math.round(20f * length.getValue()));
        float g = gravity.getValue() * (comet ? 0.004f : 0.012f);
        for (int i = 0; i < count && particles.size() < maxParticles.getInt(); i++) {
            Vec3d at = entity.getEntityPos().add((rng.nextDouble() - 0.5) * entity.getWidth(),
                    entity.getHeight() * (comet ? 0.45 : 0.2 + rng.nextDouble() * 0.6), (rng.nextDouble() - 0.5) * entity.getWidth());
            Vec3d vel = delta.multiply(comet ? -0.15 : 0.05).add((rng.nextDouble() - 0.5) * 0.04, rng.nextDouble() * 0.03, (rng.nextDouble() - 0.5) * 0.04);
            particles.add(new TrailParticle(at, vel, nextColor(spawned++ * 9), comet ? 0.07f + rng.nextFloat() * 0.05f : 0.035f + rng.nextFloat() * 0.03f,
                    g, life + rng.nextInt(Math.max(1, life / 2))));
        }
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        draw(e);
    }

    private void draw(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null) return;
        float fade = linger.value();
        if (fade <= 0.005f) return;
        int hidden = hideFirstPerson.isValue() && mc.options.getPerspective().isFirstPerson() ? mc.player.getId() : Integer.MIN_VALUE;
        float pt = e.getPartialTicks();
        switch (style.getSelected()) {
            case "Ribbon" -> {
                if (!paths.isEmpty()) renderer.ribbons(e.getStack(), pt, paths, color, size.getValue(),
                        (long) (length.getValue() * 1000f), glow.isValue(), fade, hidden);
            }
            case "Dashes" -> {
                if (!visibleDashes.isEmpty()) renderer.dashes(e.getStack(), pt, visibleDashes, orientation.isSelected("Motion"),
                        size.getValue(), glow.isValue(), fade, hidden);
            }
            default -> {
                if (particles.isEmpty()) return;
                List<Entity> heads = new ArrayList<>(movingHeads);
                if (hidden != Integer.MIN_VALUE) heads.remove(mc.player);
                renderer.particles(e.getStack(), pt, particles, style.isSelected("Comet"), size.getValue(), glow.isValue(), fade, heads);
            }
        }
    }
}
