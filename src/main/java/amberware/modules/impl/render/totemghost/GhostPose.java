package amberware.modules.impl.render.totemghost;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

public final class GhostPose {
    public static final float[][] PARTS = {
            {-0.25f, 1.5f, -0.25f, 0.25f, 2.0f, 0.25f},
            {-0.25f, 0.75f, -0.125f, 0.25f, 1.5f, 0.125f},
            {0.25f, 0.75f, -0.125f, 0.5f, 1.5f, 0.125f},
            {-0.5f, 0.75f, -0.125f, -0.25f, 1.5f, 0.125f},
            {0.0f, 0.0f, -0.125f, 0.25f, 0.75f, 0.125f},
            {-0.25f, 0.0f, -0.125f, 0.0f, 0.75f, 0.125f}
    };
    public static final float[][] PIVOTS = {
            {0.0f, 1.5f, 0.0f}, {0.0f, 0.75f, 0.0f}, {0.375f, 1.4f, 0.0f}, {-0.375f, 1.4f, 0.0f}, {0.125f, 0.75f, 0.0f}, {-0.125f, 0.75f, 0.0f}
    };
    public static final int COUNT = PARTS.length;

    public final float bodyYaw;
    public final float headYaw;
    public final float[] pitch = new float[COUNT];

    private GhostPose(float bodyYaw, float headYaw) {
        this.bodyYaw = bodyYaw;
        this.headYaw = headYaw;
    }

    public static GhostPose of(Entity entity) {
        if (!(entity instanceof LivingEntity le)) return new GhostPose(entity.getYaw(), 0.0f);
        GhostPose pose = new GhostPose(le.getBodyYaw(),
                MathHelper.clamp(MathHelper.wrapDegrees(le.getHeadYaw() - le.getBodyYaw()), -75.0f, 75.0f));
        float swing = le.limbAnimator.getAnimationProgress();
        float amount = Math.min(le.limbAnimator.getSpeed(), 1.0f);
        pose.pitch[0] = le.getPitch();
        pose.pitch[2] = (float) Math.toDegrees(MathHelper.cos(swing * 0.6662f + (float) Math.PI) * amount);
        pose.pitch[3] = (float) Math.toDegrees(MathHelper.cos(swing * 0.6662f) * amount);
        pose.pitch[4] = (float) Math.toDegrees(MathHelper.cos(swing * 0.6662f) * 1.4f * amount);
        pose.pitch[5] = (float) Math.toDegrees(MathHelper.cos(swing * 0.6662f + (float) Math.PI) * 1.4f * amount);
        return pose;
    }

    public static float[] centre(int part) {
        float[] p = PARTS[part];
        return new float[]{(p[0] + p[3]) * 0.5f, (p[1] + p[4]) * 0.5f, (p[2] + p[5]) * 0.5f};
    }
}
