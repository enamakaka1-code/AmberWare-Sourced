package amberware.modules.impl.render.trails;

import net.minecraft.util.math.Vec3d;

public final class TrailParticle {
    public Vec3d pos, prev, vel;
    public final int color;
    public final float size;
    public final float roll;
    public final float spin;
    private final float gravity;
    private final int maxAge;
    private int age;

    public TrailParticle(Vec3d pos, Vec3d vel, int color, float size, float gravity, int maxAge) {
        this.pos = this.prev = pos;
        this.vel = vel;
        this.color = color;
        this.size = size;
        this.gravity = gravity;
        this.maxAge = Math.max(2, maxAge);
        this.roll = (float) (Math.random() * Math.PI * 2);
        this.spin = (float) (Math.random() - 0.5) * 0.4f;
    }

    public void tick() {
        prev = pos;
        pos = pos.add(vel);
        vel = new Vec3d(vel.x * 0.9, vel.y * 0.9 - gravity, vel.z * 0.9);
        age++;
    }

    public boolean dead() {
        return age >= maxAge;
    }

    public float life01(float pt) {
        return Math.min(1f, (age + pt) / maxAge);
    }

    public Vec3d renderPos(float pt) {
        return prev.lerp(pos, pt);
    }
}
