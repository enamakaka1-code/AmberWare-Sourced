package amberware.modules.impl.render.rain;

import amberware.IMinecraft;
import amberware.modules.impl.render.reflections.ShelterMap;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

public final class RainField implements IMinecraft {
    public static final int MAX_DROPS = 16000;
    public static final int MAX_SPLASHES = 1400;
    private static final double SPAWN_ABOVE = 24.0;
    private static final double KILL_BELOW = 28.0;

    final double[] x = new double[MAX_DROPS], y = new double[MAX_DROPS], z = new double[MAX_DROPS];
    final float[] fall = new float[MAX_DROPS];
    final float[] windK = new float[MAX_DROPS];
    final float[] shade = new float[MAX_DROPS];
    final int[] ground = new int[MAX_DROPS];
    int count;

    final double[] sx = new double[MAX_SPLASHES], sy = new double[MAX_SPLASHES], sz = new double[MAX_SPLASHES];
    final int[] sAge = new int[MAX_SPLASHES], sLife = new int[MAX_SPLASHES], sSeed = new int[MAX_SPLASHES];
    final boolean[] sWater = new boolean[MAX_SPLASHES];
    int splashCount;

    float windX, windZ;

    private final Random rng = new Random();
    private final BlockPos.Mutable probe = new BlockPos.Mutable();
    private long ticks;

    public void clear() {
        count = 0;
        splashCount = 0;
    }

    public long ticks() {
        return ticks;
    }

    public void tick(Vec3d cam, int target, float radius, float baseWindX, float baseWindZ, boolean gusts,
                     boolean splashes, float splashRange) {
        ticks++;
        ShelterMap shelter = ShelterMap.get();
        shelter.tick();

        float gust = gusts ? 1f + 0.35f * MathHelper.sin(ticks * 0.043f) + 0.2f * MathHelper.sin(ticks * 0.131f + 1.7f) : 1f;
        windX = baseWindX * gust;
        windZ = baseWindZ * gust;

        target = MathHelper.clamp(target, 0, MAX_DROPS);
        while (count < target) spawn(count++, cam, radius, true, shelter);
        if (count > target) count = target;

        ageSplashes();

        double r2 = radius * radius * 1.3225;
        double splash2 = splashRange * splashRange;
        for (int i = 0; i < count; i++) {
            x[i] += windX * windK[i];
            z[i] += windZ * windK[i];
            y[i] -= fall[i];
            int top = shelter.top(MathHelper.floor(x[i]), MathHelper.floor(z[i]));
            ground[i] = top;
            double dx = x[i] - cam.x, dz = z[i] - cam.z;
            if (y[i] <= top) {
                if (splashes && dx * dx + dz * dz + (top - cam.y) * (top - cam.y) < splash2) {
                    addSplash(x[i], top, z[i]);
                }
                spawn(i, cam, radius, false, shelter);
            } else if (dx * dx + dz * dz > r2 || y[i] < cam.y - KILL_BELOW) {
                spawn(i, cam, radius, false, shelter);
            }
        }
    }

    private void spawn(int i, Vec3d cam, float radius, boolean anywhere, ShelterMap shelter) {
        float speed = 0.44f + rng.nextFloat() * 0.16f;
        double ticksToGround = SPAWN_ABOVE / speed;
        double angle = rng.nextDouble() * Math.PI * 2.0;
        double r = radius * Math.sqrt(rng.nextDouble());
        float k = 0.8f + rng.nextFloat() * 0.4f;
        double px = cam.x + Math.cos(angle) * r - windX * k * ticksToGround * 0.5;
        double pz = cam.z + Math.sin(angle) * r - windZ * k * ticksToGround * 0.5;
        int top = shelter.top(MathHelper.floor(px), MathHelper.floor(pz));
        double high = cam.y + SPAWN_ABOVE;
        double py;
        if (anywhere) {
            double low = Math.max(top, cam.y - KILL_BELOW + 2.0);
            py = low < high ? low + rng.nextDouble() * (high - low) : high;
        } else {
            py = high + rng.nextDouble() * speed;
        }
        if (py <= top) py = top + 0.5 + rng.nextDouble() * 2.0;
        x[i] = px;
        y[i] = py;
        z[i] = pz;
        fall[i] = speed;
        windK[i] = k;
        shade[i] = 0.5f + rng.nextFloat() * 0.5f;
        ground[i] = top;
    }

    private void addSplash(double px, int top, double pz) {
        if (splashCount >= MAX_SPLASHES) return;
        int s = splashCount++;
        sx[s] = px;
        sy[s] = top;
        sz[s] = pz;
        sAge[s] = 0;
        sSeed[s] = rng.nextInt();
        probe.set(MathHelper.floor(px), top - 1, MathHelper.floor(pz));
        FluidState fluid = mc.world.getFluidState(probe);
        boolean water = !fluid.isEmpty();
        sWater[s] = water;
        if (water) sy[s] = top - 1 + fluid.getHeight(mc.world, probe);
        sLife[s] = water ? 14 + rng.nextInt(6) : 7 + rng.nextInt(4);
    }

    private void ageSplashes() {
        for (int s = 0; s < splashCount; ) {
            if (++sAge[s] >= sLife[s]) {
                int last = --splashCount;
                sx[s] = sx[last];
                sy[s] = sy[last];
                sz[s] = sz[last];
                sAge[s] = sAge[last];
                sLife[s] = sLife[last];
                sSeed[s] = sSeed[last];
                sWater[s] = sWater[last];
            } else {
                s++;
            }
        }
    }

    public Vec3d randomHit(Vec3d cam, float range) {
        ShelterMap shelter = ShelterMap.get();
        for (int attempt = 0; attempt < 6; attempt++) {
            double px = cam.x + (rng.nextDouble() * 2 - 1) * range;
            double pz = cam.z + (rng.nextDouble() * 2 - 1) * range;
            int top = shelter.top(MathHelper.floor(px), MathHelper.floor(pz));
            if (top > cam.y - range && top < cam.y + range * 2) return new Vec3d(px, top, pz);
        }
        return null;
    }

    public Random random() {
        return rng;
    }
}
