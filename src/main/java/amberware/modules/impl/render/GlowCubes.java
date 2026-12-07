package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.ambientfx.Linger;
import amberware.modules.impl.render.glowcubes.GlowCube;
import amberware.modules.impl.render.glowcubes.GlowCubeRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColorMode;
import amberware.util.render.fx.FxMath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.List;

public class GlowCubes extends ModuleStructure {
    public static GlowCubes getInstance() {
        return Instance.get(GlowCubes.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Look", "Motion", "Spawn");

    private final FxColorMode color = new FxColorMode("Colour", "Gradient", 0xFF60A5FA, 0xFFA855F7, () -> page.isSelected("Look"));

    private final SelectSetting shape = new SelectSetting("Shape", "What floats around. Mixed uses all shapes.")
            .value("Cube", "Diamond", "Tetra", "Pyramid", "Mixed").visible(() -> page.isSelected("Look"));

    private final SliderSettings size = new SliderSettings("Size", "Half-size of every shape in blocks.")
            .range(0.08f, 0.6f).setValue(0.22f).visible(() -> page.isSelected("Look"));

    private final SliderSettings faceOpacity = new SliderSettings("Face opacity", "How solid the faces look. 0 = only edges.")
            .range(0f, 0.6f).setValue(0.18f).visible(() -> page.isSelected("Look"));

    private final BooleanSetting wireframe = new BooleanSetting("Edges", "Bright glowing edges.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final BooleanSetting glow = new BooleanSetting("Glow", "Soft light halo behind every shape.")
            .setValue(true).visible(() -> page.isSelected("Look"));

    private final SelectSetting motion = new SelectSetting("Motion",
            "Bounce: thrown up, falls and bounces off blocks. Float: weightless drifting. Rain: falls from the sky and shatters.")
            .value("Bounce", "Float", "Rain").visible(() -> page.isSelected("Motion"));

    private final SliderSettings bounciness = new SliderSettings("Bounciness", "Speed a shape keeps when it hits a block.")
            .range(0.2f, 1f).setValue(0.85f).visible(() -> page.isSelected("Motion") && motion.isSelected("Bounce"));

    private final SliderSettings spin = new SliderSettings("Spin speed", "How fast shapes tumble.")
            .range(0f, 3f).setValue(1f).visible(() -> page.isSelected("Motion"));

    private final SliderSettings lifetime = new SliderSettings("Lifetime", "Seconds before a shape fades out.")
            .range(0.5f, 8f).setValue(2f).visible(() -> page.isSelected("Motion"));

    private final SliderSettings count = new SliderSettings("Max shapes", "How many can exist at once. Lower it for more FPS.")
            .range(10, 300).setValue(90f).visible(() -> page.isSelected("Spawn"));

    private final SliderSettings rate = new SliderSettings("Spawn rate", "New shapes per tick.")
            .range(1, 8).setValue(3f).visible(() -> page.isSelected("Spawn"));

    private final SliderSettings radius = new SliderSettings("Spawn radius", "How far around you shapes appear.")
            .range(6, 40).setValue(20f).visible(() -> page.isSelected("Spawn"));

    private final List<GlowCube> cubes = new ArrayList<>();
    private final GlowCubeRenderer renderer = new GlowCubeRenderer();
    private final Linger linger = new Linger();

    public GlowCubes() {
        super("GlowCubes", "Glowing shapes bounce, float or rain around you", ModuleCategory.RENDER);
        settings(page, color.mode, color.first, color.second, shape, size, faceOpacity, wireframe, glow,
                motion, bounciness, spin, lifetime, count, rate, radius);
    }

    @Override
    public void activate() {
        linger.enter();
    }

    @Override
    public void deactivate() {
        linger.leave(this::draw, cubes::clear);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        cubes.clear();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.player == null || mc.world == null) return;
        GlowCube.Motion mode = switch (motion.getSelected()) {
            case "Float" -> GlowCube.Motion.FLOAT;
            case "Rain" -> GlowCube.Motion.RAIN;
            default -> GlowCube.Motion.BOUNCE;
        };
        int r = radius.getInt();
        long life = (long) (lifetime.getValue() * 1000f);
        for (int i = 0; i < rate.getInt() && cubes.size() < count.getInt(); i++) {
            Vec3d spawn = spawnPoint(mode, r);
            if (spawn == null) continue;
            Vec3d vel = switch (mode) {
                case FLOAT -> new Vec3d(FxMath.randomValue(-0.15f, 0.15f), FxMath.randomValue(-0.05f, 0.08f), FxMath.randomValue(-0.15f, 0.15f));
                case RAIN -> new Vec3d(FxMath.randomValue(-0.05f, 0.05f), 0, FxMath.randomValue(-0.05f, 0.05f));
                default -> new Vec3d(mc.player.getVelocity().x + FxMath.randomValue(-0.6f, 0.6f), FxMath.randomValue(-0.01, 0.44),
                        mc.player.getVelocity().z + FxMath.randomValue(-0.6f, 0.6f));
            };
            cubes.add(new GlowCube(spawn, vel, mode == GlowCube.Motion.RAIN ? life * 4 : life, mode, GlowCubeRenderer.pick(shape.getSelected())));
        }
    }

    private Vec3d spawnPoint(GlowCube.Motion mode, int r) {
        Vec3d around = mc.player.getEntityPos().add(FxMath.randomValue(-r, r), 0.0, FxMath.randomValue(-r, r));
        if (mode == GlowCube.Motion.FLOAT) {
            Vec3d p = around.add(0, FxMath.randomValue(-1f, 6f), 0);
            return mc.world.isAir(BlockPos.ofFloored(p)) ? p : null;
        }
        BlockPos top = mc.world.getTopPosition(Heightmap.Type.MOTION_BLOCKING, BlockPos.ofFloored(around));
        if (mode == GlowCube.Motion.RAIN) {
            double y = Math.max(top.getY(), mc.player.getY()) + FxMath.randomValue(10f, 18f);
            return new Vec3d(around.x, y, around.z);
        }
        Vec3d spawn = new Vec3d(top.getX() + FxMath.randomValue(-3f, 3f), mc.player.getY() + FxMath.randomValue(mc.player.getHeight(), r),
                top.getZ() + FxMath.randomValue(-3f, 3f));
        while (!mc.world.isAir(BlockPos.ofFloored(spawn)) && spawn.y < mc.world.getTopYInclusive()) spawn = spawn.add(0, 1, 0);
        return spawn;
    }

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        draw(e);
    }

    private void draw(WorldRenderEvent e) {
        if (mc.player == null || mc.world == null || cubes.isEmpty()) return;
        renderer.step(cubes, bounciness.getValue());
        renderer.render(e.getStack(), cubes, new GlowCubeRenderer.Look(color, size.getValue(), bounciness.getValue(), spin.getValue(),
                wireframe.isValue(), glow.isValue(), faceOpacity.getValue(), linger.value()));
    }
}
