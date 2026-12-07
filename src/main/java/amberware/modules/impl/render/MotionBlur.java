package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.motionblur.MotionBlurRenderer;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.render.Render3D;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public class MotionBlur extends ModuleStructure {
    private static final double TELEPORT_DISTANCE = 6.0;

    public SliderSettings strength = new SliderSettings("Strength",
            "How long the blur trails are. 1 = everything is smeared across the full distance it moved in one "
                    + "frame. 0.5 looks like a film camera, higher is more dramatic.")
            .range(0.1f, 2.0f)
            .setValue(0.6f);

    public SelectSetting quality = new SelectSetting("Quality",
            "How many samples make up each trail. Higher is smoother on fast flicks and costs more GPU.")
            .value("Low", "Medium", "High", "Ultra")
            .selected("High");

    public SliderSettings movement = new SliderSettings("Movement blur",
            "Blur from walking, sprinting and flying, not just from turning your view. 0 = only turning blurs.")
            .range(0.0f, 1.0f)
            .setValue(0.35f);

    public SliderSettings maxBlur = new SliderSettings("Max blur",
            "The longest a trail can get, in percent of the screen, so fast flicks stay readable.")
            .range(1.0f, 15.0f)
            .setValue(6.0f);

    public BooleanSetting fpsIndependent = new BooleanSetting("Same at any FPS",
            "Keeps the amount of blur the same no matter your frame rate. Off = like a real camera, the higher "
                    + "your FPS the less blur you see.")
            .setValue(true);

    private final MotionBlurRenderer renderer = new MotionBlurRenderer();
    private final Matrix4f prevViewProj = new Matrix4f();
    private final Matrix4f viewProj = new Matrix4f();
    private final Matrix4f invViewProj = new Matrix4f();
    private final Vector3f motion = new Vector3f();
    private Vec3d prevCamera;
    private boolean hasPrevious;
    private long lastNanos;

    public MotionBlur() {
        super("MotionBlur", "Camera motion blur when turning and moving", ModuleCategory.RENDER);
        settings(strength, quality, movement, maxBlur, fpsIndependent);
    }

    @Override
    public void activate() {
        hasPrevious = false;
        lastNanos = 0L;
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (mc.world == null || mc.player == null) return;

        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 1f / 60f : (now - lastNanos) / 1e9f;
        lastNanos = now;

        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(e.getStack().peek().getPositionMatrix());
        new Matrix4f(Render3D.lastProjMat).mul(modelView, viewProj);
        Vec3d camera = mc.gameRenderer.getCamera().getCameraPos();

        boolean valid = hasPrevious && prevCamera != null && dt < 0.2f
                && prevCamera.squaredDistanceTo(camera) < TELEPORT_DISTANCE * TELEPORT_DISTANCE;

        if (valid) {
            float move = movement.getValue();
            motion.set((float) (camera.x - prevCamera.x) * move,
                    (float) (camera.y - prevCamera.y) * move,
                    (float) (camera.z - prevCamera.z) * move);

            boolean still = viewProj.equals(prevViewProj, 1e-6f) && motion.lengthSquared() < 1e-10f;
            if (!still) {
                float scale = strength.getValue();
                if (fpsIndependent.isValue()) {
                    scale *= MathHelper.clamp((1f / 60f) / Math.max(dt, 1e-4f), 0.2f, 6f);
                }
                viewProj.invert(invViewProj);
                renderer.render(invViewProj, prevViewProj, motion, scale, samples(), maxBlur.getValue() / 100f, modelView);
            }
        }

        prevViewProj.set(viewProj);
        prevCamera = camera;
        hasPrevious = true;
    }

    private int samples() {
        return switch (quality.getSelected()) {
            case "Low" -> 8;
            case "Medium" -> 12;
            case "Ultra" -> 26;
            default -> 18;
        };
    }
}
