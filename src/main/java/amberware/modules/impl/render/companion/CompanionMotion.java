package amberware.modules.impl.render.companion;

import amberware.IMinecraft;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.RaycastContext;

public final class CompanionMotion implements IMinecraft {
    public Vec3d pos;
    public float yaw, walkCycle, walkAmount;
    private long lastFrame;

    public void reset() {
        pos = null;
        walkCycle = 0f;
        walkAmount = 0f;
        lastFrame = 0L;
    }

    public Vec3d desired(LivingEntity target, float pt, String position, double distance) {
        Vec3d at = target.getLerpedPos(pt);
        if (target == mc.player) {
            double r = Math.toRadians(mc.player.getYaw());
            Vec3d look = new Vec3d(-Math.sin(r), 0, Math.cos(r));
            Vec3d right = new Vec3d(-Math.cos(r), 0, -Math.sin(r));
            Vec3d offset = switch (position) {
                case "Front" -> look;
                case "Behind" -> look.multiply(-1);
                case "Left" -> right.multiply(-0.85).add(look.multiply(0.35)).normalize();
                default -> right.multiply(0.85).add(look.multiply(0.35)).normalize();
            };
            return at.add(offset.multiply(distance));
        }
        Vec3d away = at.subtract(mc.player.getLerpedPos(pt));
        away = away.horizontalLengthSquared() < 1.0E-4 ? new Vec3d(0, 0, 1) : new Vec3d(away.x, 0, away.z).normalize();
        return at.add(away.multiply(0.95));
    }

    public void update(Vec3d want, LivingEntity lookTarget, boolean groundSnap, float hover, float scale, boolean chasing) {
        long now = System.nanoTime();
        float dt = lastFrame == 0L ? 0.05f : MathHelper.clamp((now - lastFrame) / 1.0E9f, 0f, 0.08f);
        lastFrame = now;
        if (groundSnap) want = new Vec3d(want.x, ground(want) + hover, want.z);
        else want = want.add(0, hover, 0);

        Vec3d prev = pos;
        if (pos == null || pos.squaredDistanceTo(want) > 256.0) {
            pos = want;
        } else {
            Vec3d to = want.subtract(pos);
            double flat = Math.sqrt(to.x * to.x + to.z * to.z);
            if (flat > 0.24) {
                double speed = chasing ? 6.2 : 4.6;
                double step = Math.min(flat, speed * dt);
                pos = pos.add(to.x / flat * step, 0, to.z / flat * step);
            }
            pos = new Vec3d(pos.x, MathHelper.lerp(Math.min(1f, dt * 14f), pos.y, want.y), pos.z);
        }

        double moved = 0;
        if (prev != null) moved = Math.sqrt((pos.x - prev.x) * (pos.x - prev.x) + (pos.z - prev.z) * (pos.z - prev.z));
        float targetWalk = dt <= 0f ? 0f : MathHelper.clamp((float) (moved / dt) * 0.22f, 0f, 1f);
        walkAmount = MathHelper.lerp(0.2f, walkAmount, targetWalk);
        if (walkAmount < 0.03f) walkAmount = 0f;
        walkCycle += (float) moved * 9f / Math.max(0.35f, scale);

        Vec3d look = lookTarget.getEntityPos().subtract(pos);
        float targetYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        yaw += MathHelper.wrapDegrees(targetYaw - yaw) * 0.2f;
    }

    private double ground(Vec3d p) {
        Vec3d from = new Vec3d(p.x, p.y + 1.5, p.z), to = new Vec3d(p.x, p.y - 4.0, p.z);
        BlockHitResult hit = mc.world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getPos().y : p.y;
    }

    public float light() {
        BlockPos at = BlockPos.ofFloored(pos.x, pos.y + 0.3, pos.z);
        int block = mc.world.getLightLevel(LightType.BLOCK, at);
        int sky = mc.world.getLightLevel(LightType.SKY, at) - mc.world.getAmbientDarkness();
        return 0.3f + 0.7f * Math.max(block, Math.max(0, sky)) / 15f;
    }
}
