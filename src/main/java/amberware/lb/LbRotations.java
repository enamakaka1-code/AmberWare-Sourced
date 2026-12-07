package amberware.lb;

import amberware.modules.impl.combat.aura.Angle;
import amberware.modules.impl.combat.aura.AngleConfig;
import amberware.modules.impl.combat.aura.AngleConnection;
import amberware.modules.module.ModuleStructure;
import amberware.util.math.TaskPriority;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class LbRotations {
    private LbRotations() {
    }

    public static void aim(ModuleStructure owner, float yaw, float pitch, boolean moveCorrection, TaskPriority priority) {
        AngleConnection.INSTANCE.rotateTo(new Angle(yaw, pitch), new AngleConfig(moveCorrection), priority, owner);
    }

    public static void aim(ModuleStructure owner, float yaw, float pitch, boolean moveCorrection) {
        aim(owner, yaw, pitch, moveCorrection, TaskPriority.HIGH_IMPORTANCE_1);
    }

    public static float serverYaw() {
        Angle angle = AngleConnection.INSTANCE.getRotation();
        return angle != null ? angle.getYaw() : MinecraftClient.getInstance().player.getYaw();
    }

    public static float serverPitch() {
        Angle angle = AngleConnection.INSTANCE.getRotation();
        return angle != null ? angle.getPitch() : MinecraftClient.getInstance().player.getPitch();
    }

    public static float[] rotationTo(Vec3d target) {
        Vec3d eyes = MinecraftClient.getInstance().player.getEyePos();
        double dx = target.x - eyes.x, dy = target.y - eyes.y, dz = target.z - eyes.z;
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        return new float[]{MathHelper.wrapDegrees(yaw), MathHelper.clamp(pitch, -90f, 90f)};
    }
}
