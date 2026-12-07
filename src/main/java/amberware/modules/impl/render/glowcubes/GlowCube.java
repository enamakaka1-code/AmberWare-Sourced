package amberware.modules.impl.render.glowcubes;

import amberware.IMinecraft;
import amberware.modules.impl.render.ambientfx.Shapes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

public final class GlowCube implements IMinecraft {
    public enum Motion { BOUNCE, FLOAT, RAIN }

    private static final double GRAVITY = 1.0E-4;
    private static final int SHARDS = 5;

    double x, y, z;
    private double mx, my, mz;
    final Motion motion;
    final Shapes.Shape shape;
    final Vector3f spinAxis;
    final float phase;
    final int index;
    private final long born = System.currentTimeMillis();
    private final long life;
    private float fadeIn;
    private float fadeOut = 1f;
    private boolean leaving;

    boolean impacted;
    float impact01;
    final double[][] shards = new double[SHARDS][6];

    public GlowCube(Vec3d pos, Vec3d velocity, long life, Motion motion, Shapes.Shape shape) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        this.x = pos.x;
        this.y = pos.y;
        this.z = pos.z;
        this.mx = velocity.x * 0.05;
        this.my = velocity.y * 0.05;
        this.mz = velocity.z * 0.05;
        this.life = life;
        this.motion = motion;
        this.shape = shape;
        this.spinAxis = new Vector3f(r.nextFloat() - 0.5f, r.nextFloat() - 0.5f, r.nextFloat() - 0.5f).normalize();
        this.phase = r.nextFloat() * 100f;
        this.index = r.nextInt(1000);
    }

    void update(long now, float ticks, float bounce) {
        fadeIn = Math.min(1f, fadeIn + 0.04f * ticks);
        switch (motion) {
            case BOUNCE -> bounceStep(ticks, bounce);
            case FLOAT -> {
                double bob = Math.sin((now % 100000L) / 700.0 + phase) * 0.0012;
                x += mx * ticks;
                y += (my + bob) * ticks;
                z += mz * ticks;
                mx *= Math.pow(0.995, ticks);
                my *= Math.pow(0.995, ticks);
                mz *= Math.pow(0.995, ticks);
            }
            case RAIN -> rainStep(ticks);
        }
        if (!leaving && now - born > life && !impacted) leaving = true;
        if (leaving) fadeOut = Math.max(0f, fadeOut - 0.012f * ticks);
    }

    private void bounceStep(float ticks, float bounce) {
        double nx = x + mx * ticks, ny = y + my * ticks, nz = z + mz * ticks;
        if (hit(nx, y, z)) mx = -mx * bounce;
        else x = nx;
        if (hit(x, ny, z)) my = -my * bounce;
        else y = ny;
        if (hit(x, y, nz)) mz = -mz * bounce;
        else z = nz;
        my -= GRAVITY * ticks;
    }

    private void rainStep(float ticks) {
        if (impacted) {
            impact01 = Math.min(1f, impact01 + 0.035f * ticks);
            for (double[] s : shards) {
                s[0] += s[3] * ticks;
                s[1] += s[4] * ticks;
                s[2] += s[5] * ticks;
                s[4] -= 0.0018 * ticks;
            }
            return;
        }
        my -= 0.0009 * ticks;
        double ny = y + my * ticks;
        if (hit(x, ny, z)) {
            impacted = true;
            y = Math.floor(ny) + 1.0;
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (double[] s : shards) {
                s[0] = x;
                s[1] = y + 0.05;
                s[2] = z;
                double a = r.nextDouble() * Math.PI * 2, sp = 0.02 + r.nextDouble() * 0.025;
                s[3] = Math.cos(a) * sp;
                s[4] = 0.025 + r.nextDouble() * 0.03;
                s[5] = Math.sin(a) * sp;
            }
        } else {
            x += mx * ticks;
            y = ny;
            z += mz * ticks;
        }
    }

    float alpha() {
        float a = Math.min(fadeIn, fadeOut);
        if (impacted) a *= 1f - impact01;
        return MathHelper.clamp(a, 0f, 1f);
    }

    boolean dead() {
        return (leaving && fadeOut <= 0.01f) || (impacted && impact01 >= 1f) || y < mc.world.getBottomY() - 8;
    }

    private static boolean hit(double px, double py, double pz) {
        BlockPos pos = BlockPos.ofFloored(px, py, pz);
        return mc.world.getBlockState(pos).isFullCube(mc.world, pos);
    }
}
