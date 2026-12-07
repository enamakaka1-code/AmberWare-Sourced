package amberware.modules.impl.combat.pvpbot;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

final class TargetTracker {
    private static final int SIZE = 6;

    private final Vec3d[] history = new Vec3d[SIZE];
    private int count, head;
    private PlayerEntity tracked;
    private int ticksSinceSwing = 100;
    private boolean wasSwinging;

    void update(PlayerEntity target) {
        if (target != tracked) {
            tracked = target;
            count = 0;
            head = 0;
            ticksSinceSwing = 100;
            wasSwinging = false;
        }
        if (target == null) return;
        history[head] = target.getEntityPos();
        head = (head + 1) % SIZE;
        if (count < SIZE) count++;

        boolean swinging = target.handSwinging;
        if (swinging && (!wasSwinging || target.handSwingTicks == 0)) ticksSinceSwing = 0;
        else if (ticksSinceSwing < 100) ticksSinceSwing++;
        wasSwinging = swinging;
    }

    Vec3d velocity() {
        if (count < 2) return Vec3d.ZERO;
        int samples = Math.min(count, 4);
        Vec3d newest = history[(head - 1 + SIZE) % SIZE];
        Vec3d oldest = history[(head - samples + SIZE) % SIZE];
        return newest.subtract(oldest).multiply(1.0 / (samples - 1));
    }

    Vec3d predict(double ticks) {
        if (tracked == null) return Vec3d.ZERO;
        Vec3d v = velocity();
        return tracked.getEntityPos().add(v.x * ticks, 0, v.z * ticks);
    }

    boolean swungWithin(int ticks) {
        return ticksSinceSwing <= ticks;
    }

    double closingSpeed(Vec3d from) {
        if (tracked == null) return 0;
        Vec3d v = velocity();
        Vec3d toUs = from.subtract(tracked.getEntityPos());
        double length = Math.sqrt(toUs.x * toUs.x + toUs.z * toUs.z);
        if (length < 1.0E-4) return 0;
        return (v.x * toUs.x + v.z * toUs.z) / length;
    }
}
