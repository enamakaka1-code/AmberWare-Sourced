package amberware.modules.impl.combat.pvpbot;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

final class Ballistics {
    static final double BOW_SPEED = 3.0, CROSSBOW_SPEED = 3.15, PEARL_SPEED = 1.5;
    private static final double ARROW_GRAVITY = 0.05, PEARL_GRAVITY = 0.03, DRAG = 0.99;

    record Shot(float pitch, double ticks) {}

    private Ballistics() {
    }

    static Shot arrow(double distance, double rise, double speed) {
        if (distance < 0.3) return new Shot(rise > 0 ? -89f : 89f, 1);
        double low = Math.toDegrees(Math.atan2(rise, distance));
        double[] at = heightAt(distance, low, speed);
        if (at != null && at[0] >= rise) return new Shot((float) -low, at[1]);
        double high = low;
        while (true) {
            high += 1.5;
            if (high > 85) return null;
            at = heightAt(distance, high, speed);
            if (at != null && at[0] >= rise) break;
            low = high;
        }
        for (int i = 0; i < 18; i++) {
            double mid = (low + high) / 2;
            double[] m = heightAt(distance, mid, speed);
            if (m != null && m[0] >= rise) high = mid;
            else low = mid;
        }
        at = heightAt(distance, high, speed);
        return at == null ? null : new Shot((float) -high, at[1]);
    }

    private static double[] heightAt(double distance, double angle, double speed) {
        double rad = Math.toRadians(angle);
        double vx = Math.cos(rad) * speed, vy = Math.sin(rad) * speed;
        double x = 0, y = 0;
        for (int t = 1; t <= 120; t++) {
            double nx = x + vx, ny = y + vy;
            if (nx >= distance) {
                double f = (distance - x) / (nx - x);
                return new double[]{y + (ny - y) * f, t - 1 + f};
            }
            x = nx;
            y = ny;
            vx *= DRAG;
            vy = vy * DRAG - ARROW_GRAVITY;
            if (vx < 0.02) return null;
        }
        return null;
    }

    static boolean clearArrow(World world, PlayerEntity shooter, float yaw, float pitch, double speed, double ticks, Vec3d carried) {
        Vec3d pos = new Vec3d(shooter.getX(), shooter.getEyeY() - 0.1, shooter.getZ());
        Vec3d v = Vec3d.fromPolar(pitch, yaw).multiply(speed).add(carried);
        for (int t = 0; t < (int) ticks; t++) {
            Vec3d next = pos.add(v);
            BlockHitResult hit = world.raycast(new RaycastContext(pos, next, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, shooter));
            if (hit.getType() != HitResult.Type.MISS) return false;
            pos = next;
            v = new Vec3d(v.x * DRAG, v.y * DRAG - ARROW_GRAVITY, v.z * DRAG);
        }
        return true;
    }

    static Vec3d pearl(World world, PlayerEntity thrower, float yaw, float pitch) {
        Vec3d pos = new Vec3d(thrower.getX(), thrower.getEyeY() - 0.1, thrower.getZ());
        Vec3d v = Vec3d.fromPolar(pitch, yaw).multiply(PEARL_SPEED).add(carried(thrower));
        for (int t = 0; t < 160; t++) {
            v = new Vec3d(v.x * DRAG, (v.y - PEARL_GRAVITY) * DRAG, v.z * DRAG);
            Vec3d next = pos.add(v);
            BlockHitResult hit = world.raycast(new RaycastContext(pos, next, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, thrower));
            if (hit.getType() != HitResult.Type.MISS) return hit.getPos();
            pos = next;
            if (pos.y < world.getBottomY() - 4) return null;
        }
        return null;
    }

    static Vec3d carried(PlayerEntity shooter) {
        Vec3d v = shooter.getVelocity();
        return new Vec3d(v.x, shooter.isOnGround() ? 0 : v.y, v.z);
    }
}
