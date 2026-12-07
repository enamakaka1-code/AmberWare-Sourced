package amberware.lb;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

public final class LbMove {
    private static int airTicks, onGroundTicks;

    private LbMove() {
    }

    private static ClientPlayerEntity player() {
        return MinecraftClient.getInstance().player;
    }

    public static boolean moving() {
        ClientPlayerEntity p = player();
        return p != null && p.input.getMovementInput().lengthSquared() > 0f;
    }

    public static float movementForward() {
        ClientPlayerEntity p = player();
        return p == null ? 0f : p.input.getMovementInput().y;
    }

    public static float movementSideways() {
        ClientPlayerEntity p = player();
        return p == null ? 0f : p.input.getMovementInput().x;
    }

    public static double horizontalSpeed(Entity entity) {
        return entity.getVelocity().horizontalLength();
    }

    public static double horizontalSpeed() {
        ClientPlayerEntity p = player();
        return p == null ? 0 : horizontalSpeed(p);
    }

    public static int airTicks() {
        return airTicks;
    }

    public static int onGroundTicks() {
        return onGroundTicks;
    }

    static void tickCounters() {
        ClientPlayerEntity p = player();
        if (p == null) {
            airTicks = onGroundTicks = 0;
        } else if (p.isOnGround()) {
            airTicks = 0;
            onGroundTicks++;
        } else {
            onGroundTicks = 0;
            airTicks++;
        }
    }

    public static float movementDirection(float facingYaw, DirectionalInput input) {
        float yaw = facingYaw;
        float forwardMultiplier;
        if (input.backwards() && !input.forwards()) {
            yaw += 180f;
            forwardMultiplier = -0.5f;
        } else if (input.forwards() && !input.backwards()) {
            forwardMultiplier = 0.5f;
        } else {
            forwardMultiplier = 1f;
        }
        if (input.left() && !input.right()) yaw -= 90f * forwardMultiplier;
        if (input.right() && !input.left()) yaw += 90f * forwardMultiplier;
        return yaw;
    }

    public static float movementDirection(DirectionalInput input) {
        return movementDirection(player().getYaw(), input);
    }

    public static float movementDirection() {
        return movementDirection(DirectionalInput.current());
    }

    public static Vec3d withStrafe(Vec3d velocity, double speed, double strength, DirectionalInput input, float yaw) {
        if (input != null && !input.isMoving()) return new Vec3d(0.0, velocity.y, 0.0);
        double keep = 1.0 - strength;
        double used = speed * strength;
        double angle = Math.toRadians(yaw);
        return new Vec3d(velocity.x * keep - Math.sin(angle) * used, velocity.y, velocity.z * keep + Math.cos(angle) * used);
    }

    public static Vec3d withStrafe(Vec3d velocity, double speed, double strength, DirectionalInput input) {
        DirectionalInput in = input == null ? DirectionalInput.current() : input;
        return withStrafe(velocity, speed, strength, input, movementDirection(in));
    }

    public static Vec3d withStrafe(Vec3d velocity, double speed, double strength) {
        return withStrafe(velocity, speed, strength, DirectionalInput.current());
    }

    public static Vec3d withStrafe(Vec3d velocity, double speed) {
        return withStrafe(velocity, speed, 1.0);
    }

    public static Vec3d withStrafe(Vec3d velocity) {
        return withStrafe(velocity, velocity.horizontalLength(), 1.0);
    }

    public static void strafe(double speed) {
        ClientPlayerEntity p = player();
        p.setVelocity(withStrafe(p.getVelocity(), speed));
    }

    public static void stopXZVelocity() {
        ClientPlayerEntity p = player();
        p.setVelocity(0.0, p.getVelocity().y, 0.0);
    }

    public static double baseSpeed() {
        ClientPlayerEntity p = player();
        double speed = 0.2873;
        var speedEffect = p.getStatusEffect(net.minecraft.entity.effect.StatusEffects.SPEED);
        if (speedEffect != null) speed *= 1.0 + 0.2 * (speedEffect.getAmplifier() + 1);
        var slowness = p.getStatusEffect(net.minecraft.entity.effect.StatusEffects.SLOWNESS);
        if (slowness != null) speed /= 1.0 + 0.2 * (slowness.getAmplifier() + 1);
        return speed;
    }
}
