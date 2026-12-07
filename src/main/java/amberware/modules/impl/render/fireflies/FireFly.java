package amberware.modules.impl.render.fireflies;

import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class FireFly {
    public enum Behaviour {
        WANDER,
        RISE,
        EMBERS,
        SWARM
    }

    private static final int TRAIL_POINTS = 14;

    final ArrayDeque<Vec3d> trail = new ArrayDeque<>();
    final List<Spark> sparks = new ArrayList<>();
    final int color;
    final float phase;
    final float sizeJitter;
    Vec3d prevPos;
    Vec3d pos;

    private final Behaviour behaviour;
    private final long born = System.currentTimeMillis();
    private final long life;
    private float fadeIn;
    private boolean dying;
    private float dyingFade = 1f;

    private float yaw, yawTarget, speed;
    private float yMotion;
    private int turnTicks;
    private float orbitAngle, orbitRadius, orbitHeight, orbitSpeed;
    private Vec3d velocity = Vec3d.ZERO;

    public FireFly(Vec3d pos, long life, int color, float speedScale, Behaviour behaviour) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        this.pos = pos;
        this.prevPos = pos;
        this.color = color;
        this.behaviour = behaviour;
        this.life = behaviour == Behaviour.EMBERS ? life / 2 : life;
        this.phase = r.nextFloat() * 100f;
        this.sizeJitter = 0.75f + r.nextFloat() * 0.5f;
        this.yaw = this.yawTarget = r.nextFloat() * 360f;
        this.speed = (0.08f + r.nextFloat() * 0.095f) * speedScale;
        this.yMotion = -0.075f + r.nextFloat() * 0.175f;
        this.orbitAngle = r.nextFloat() * MathHelper.TAU;
        this.orbitRadius = 1.4f + r.nextFloat() * 2.8f;
        this.orbitHeight = 0.3f + r.nextFloat() * 1.8f;
        this.orbitSpeed = (0.04f + r.nextFloat() * 0.05f) * (r.nextBoolean() ? 1f : -1f) * speedScale;
        if (behaviour == Behaviour.EMBERS) {
            velocity = new Vec3d(r.nextDouble(-0.03, 0.03), (0.08 + r.nextDouble() * 0.08) * speedScale, r.nextDouble(-0.03, 0.03));
        } else if (behaviour == Behaviour.RISE) {
            velocity = new Vec3d(0, (0.012 + r.nextDouble() * 0.02) * speedScale, 0);
        }
    }

    float life01() {
        return MathHelper.clamp((float) (System.currentTimeMillis() - born) / life, 0f, 1f);
    }

    float opacity() {
        return Math.min(fadeIn, dyingFade);
    }

    Behaviour behaviour() {
        return behaviour;
    }

    public void kill() {
        dying = true;
    }

    public boolean isDead() {
        return dying && dyingFade <= 0.01f;
    }

    public void update(World world, Vec3d owner, float speedScale) {
        prevPos = pos;
        fadeIn = Math.min(1f, fadeIn + 0.06f);
        if (life01() >= 1f) dying = true;
        if (dying) dyingFade = Math.max(0f, dyingFade - 0.045f);

        switch (behaviour) {
            case WANDER -> wander(world);
            case RISE -> {
                float t = (System.currentTimeMillis() % 100000L) / 1000f + phase;
                double sway = 0.012 * speedScale;
                pos = pos.add(MathHelper.sin(t * 1.3f) * sway, velocity.y, MathHelper.cos(t * 1.1f) * sway);
                if (collides(world, pos)) dying = true;
            }
            case EMBERS -> {
                velocity = new Vec3d(velocity.x * 0.96 + (ThreadLocalRandom.current().nextDouble() - 0.5) * 0.01,
                        velocity.y * 0.975, velocity.z * 0.96 + (ThreadLocalRandom.current().nextDouble() - 0.5) * 0.01);
                pos = pos.add(velocity);
                if (velocity.y < 0.01) dying = true;
            }
            case SWARM -> {
                orbitAngle += orbitSpeed;
                float bob = MathHelper.sin(orbitAngle * 2.3f + phase) * 0.35f;
                Vec3d target = owner.add(MathHelper.cos(orbitAngle) * orbitRadius, orbitHeight + bob, MathHelper.sin(orbitAngle) * orbitRadius);
                pos = pos.lerp(target, 0.08 * speedScale);
            }
        }

        trail.addLast(pos);
        while (trail.size() > TRAIL_POINTS) trail.removeFirst();
        if (behaviour != Behaviour.EMBERS && ThreadLocalRandom.current().nextFloat() < 0.6f) sparks.add(new Spark(pos));
        sparks.forEach(Spark::move);
        sparks.removeIf(Spark::expired);
    }

    private void wander(World world) {
        if (--turnTicks <= 0) {
            turnTicks = 6 + ThreadLocalRandom.current().nextInt(12);
            yawTarget = ThreadLocalRandom.current().nextFloat() * 360f;
        }
        yaw = MathHelper.lerp(0.065f, yaw, yawTarget);
        speed /= 1.005f;
        yMotion /= 1.02f;
        float rad = (float) Math.toRadians(yaw);
        double slow = collides(world, pos) ? 0.3 : 1.0;
        pos = pos.add(-MathHelper.sin(rad) * speed * slow, yMotion * slow, MathHelper.cos(rad) * speed * slow);
    }

    private static boolean collides(World world, Vec3d p) {
        double h = 0.05;
        return !world.isSpaceEmpty(new Box(p.x - h, p.y, p.z - h, p.x + h, p.y + h * 2, p.z + h));
    }

    Vec3d renderPos(float pt) {
        return prevPos.lerp(pos, pt);
    }

    static final class Spark {
        Vec3d pos, prev, vel;
        int age;
        final int maxAge = 10 + ThreadLocalRandom.current().nextInt(6);

        Spark(Vec3d from) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            pos = prev = from;
            vel = new Vec3d(r.nextDouble(-1, 1), r.nextDouble(-0.6, 1), r.nextDouble(-1, 1)).normalize().multiply(0.012 + r.nextDouble() * 0.015);
        }

        void move() {
            prev = pos;
            pos = pos.add(vel);
            vel = vel.multiply(0.82);
            age++;
        }

        boolean expired() {
            return age >= maxAge;
        }

        float life01() {
            return (float) age / maxAge;
        }
    }
}
