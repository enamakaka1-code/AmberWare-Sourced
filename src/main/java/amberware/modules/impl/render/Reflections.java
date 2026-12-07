package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.ambientfx.Linger;
import amberware.modules.impl.render.reflections.GroundFx;
import amberware.modules.impl.render.reflections.GroundFxRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import net.minecraft.block.BlockState;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

public class Reflections extends ModuleStructure {
    public static Reflections getInstance() {
        return Instance.get(Reflections.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Look", "Effects", "Quality");

    private final SliderSettings strength = new SliderSettings("Strength", "How strongly flat ground reflects.")
            .range(0.05f, 1f).setValue(0.85f).visible(() -> page.isSelected("Look"));

    private final SliderSettings mirror = new SliderSettings("Mirror",
            "0 = only glancing angles reflect, like real polished stone. 1 = a perfect mirror from every angle.")
            .range(0f, 1f).setValue(0.55f).visible(() -> page.isSelected("Look"));

    private final SliderSettings blur = new SliderSettings("Blur", "Softens the reflection. 0 = razor sharp.")
            .range(0f, 1f).setValue(0.12f).visible(() -> page.isSelected("Look"));

    private final SelectSetting surfaces = new SelectSetting("Surfaces",
            "Flat = only level ground and water. Lenient = also slightly uneven ground (snow layers, paths).")
            .value("Flat", "Lenient").visible(() -> page.isSelected("Look"));

    private final BooleanSetting mirrorEffects = new BooleanSetting("Reflect effects",
            "Trails, jump circles, orbiters, fireflies, pets and other effects around you appear in the ground.")
            .setValue(true).visible(() -> page.isSelected("Effects"));

    private final SliderSettings effectStrength = new SliderSettings("Effect brightness", "How bright the reflected effects are.")
            .range(0.1f, 1.5f).setValue(0.9f).visible(() -> page.isSelected("Effects") && mirrorEffects.isValue());

    private final SliderSettings planeTolerance = new SliderSettings("Effect reach",
            "How far above or below the ground you stand on reflected effects still show (blocks).")
            .range(0.2f, 3f).setValue(0.75f).visible(() -> page.isSelected("Effects") && mirrorEffects.isValue());

    private final SelectSetting quality = new SelectSetting("Quality",
            "Steps per reflected ray. Higher catches thinner objects further away but costs more FPS.")
            .value("Low", "Medium", "High", "Ultra").selected("Medium").visible(() -> page.isSelected("Quality"));

    private final SelectSetting resolution = new SelectSetting("Resolution",
            "Full is sharpest. Half traces a quarter of the pixels (much faster, softer edges).")
            .value("Half", "Full").selected("Full").visible(() -> page.isSelected("Quality"));

    private final SliderSettings distance = new SliderSettings("Distance", "How far a reflected ray may travel, in blocks.")
            .range(8f, 96f).setValue(40f).visible(() -> page.isSelected("Quality"));

    private final Linger linger = new Linger(0.35, 0.3);
    private boolean leaving;
    private float planeY = Float.NaN;
    private long lastPlaneNanos;

    public Reflections() {
        super("Reflections", "Shader-style reflective ground that also mirrors your effects", ModuleCategory.RENDER);
        settings(page, strength, mirror, blur, surfaces, mirrorEffects, effectStrength, planeTolerance,
                quality, resolution, distance);
        GroundFxRenderer.registerPipelines();
    }

    @Override
    public void activate() {
        leaving = false;
        planeY = Float.NaN;
        linger.enter();
    }

    @Override
    public void deactivate() {
        leaving = true;
        linger.leave(GroundFx::render, () -> {
            leaving = false;
            GroundFx.releaseIfIdle();
        });
    }

    @EventHandler(Priority.HIGH)
    public void onWorldRender(WorldRenderEvent e) {
        GroundFx.render(e);
    }

    public boolean contributes() {
        return isState() || leaving;
    }

    public void fill(GroundFxRenderer.Frame f, float pt, Vec3d cam) {
        float fade = linger.value();
        float m = mirror.getValue();
        f.strength = strength.getValue() * fade;
        f.reflectivity = 0.04f + 0.96f * m * m;
        f.blur = blur.getValue();
        f.flatness = surfaces.isSelected("Lenient") ? 0.72f : 0.88f;
        f.steps = switch (quality.getSelected()) {
            case "Low" -> 16;
            case "High" -> 48;
            case "Ultra" -> 80;
            default -> 28;
        };
        f.maxDistance = distance.getValue();
        f.thickness = 0.22f;
        f.resolution = resolution.isSelected("Full") ? 1f : 0.5f;
        if (mirrorEffects.isValue() && mc.player != null) {
            f.mirror = effectStrength.getValue() * fade;
            f.planeY = plane(pt) - (float) cam.y;
            f.planeTolerance = planeTolerance.getValue();
        }
    }

    private float plane(float pt) {
        Vec3d feet = mc.player.getLerpedPos(pt);
        float target = (float) groundBelow(feet);
        long now = System.nanoTime();
        float dt = lastPlaneNanos == 0 ? 1f : Math.min(0.25f, (now - lastPlaneNanos) / 1.0e9f);
        lastPlaneNanos = now;
        if (Float.isNaN(planeY) || Math.abs(target - planeY) > 3f) {
            planeY = target;
        } else {
            planeY += (target - planeY) * (1f - (float) Math.exp(-dt * 10f));
        }
        return planeY;
    }

    private double groundBelow(Vec3d feet) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int x = MathHelper.floor(feet.x), z = MathHelper.floor(feet.z);
        int startY = MathHelper.floor(feet.y + 0.01);
        for (int y = startY; y > startY - 8; y--) {
            pos.set(x, y, z);
            FluidState fluid = mc.world.getFluidState(pos);
            if (!fluid.isEmpty()) {
                double top = y + fluid.getHeight(mc.world, pos);
                if (top <= feet.y + 0.01) return top;
            }
            BlockState state = mc.world.getBlockState(pos);
            VoxelShape shape = state.getCollisionShape(mc.world, pos);
            if (!shape.isEmpty()) {
                double top = y + shape.getMax(Direction.Axis.Y);
                if (top <= feet.y + 0.01) return top;
            }
        }
        return feet.y;
    }
}
