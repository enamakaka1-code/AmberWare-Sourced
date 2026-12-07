package amberware.modules.impl.render.jumpcube;

import amberware.modules.impl.render.ambientfx.Shapes;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

public final class PixelCube {
    private static final int[] YAWS = {0, 90, 180, 270};
    private static final double MAX_OWNER_DIST = 6.0;

    public final Vec3d pos;
    public final int ownerId;
    final int index;
    final Shapes.Shape shape;
    private final long spawn = System.currentTimeMillis();
    private final long life;
    private float fade;
    private boolean leaving;

    int hopTicks, prevHopTicks, hopTicksMax, hopYaw;
    private double hopHeight;
    private int hopDelay;
    private int pendingTicks;
    private double pendingHeight;

    public PixelCube(Vec3d pos, int ownerId, long life, int index, Shapes.Shape shape) {
        this.pos = pos;
        this.ownerId = ownerId;
        this.life = life;
        this.index = index;
        this.shape = shape;
    }

    public boolean isRing() {
        return pos == null;
    }

    public void tick(Vec3d ownerPos) {
        prevHopTicks = hopTicks;
        if (hopDelay > 0) {
            if (--hopDelay == 0) {
                hopTicksMax = hopTicks = pendingTicks;
                hopHeight = pendingHeight;
            }
        } else if (hopTicks > 0) {
            hopTicks--;
        }
        if (!isRing() && (ownerPos == null || ownerPos.distanceTo(pos) > MAX_OWNER_DIST)) leaving = true;
        if (!isRing() && System.currentTimeMillis() - spawn > life) leaving = true;
        fade = MathHelper.clamp(fade + (leaving ? -0.12f : 0.12f), 0f, 1f);
    }

    public void tryHop(Random random, float heightScale, float speed, int delay) {
        if (hopTicks > 0 || hopDelay > 0) return;
        int ticks = Math.max(2, (int) (14f * (0.5f + 0.5f * random.nextFloat()) / speed));
        double height = (2 + random.nextInt(11)) / 16.0 * heightScale;
        hopYaw = YAWS[random.nextInt(YAWS.length)];
        if (delay <= 0) {
            hopTicksMax = hopTicks = ticks;
            hopHeight = height;
        } else {
            hopDelay = delay;
            pendingTicks = ticks;
            pendingHeight = height;
        }
    }

    public void leave() {
        leaving = true;
    }

    float alpha() {
        return fade;
    }

    double hopOffset(float pt) {
        if (hopTicksMax <= 0 || hopDelay > 0) return 0.0;
        float t = MathHelper.lerp(pt, prevHopTicks, hopTicks) / hopTicksMax;
        if (t > 0.5f) t = 1f - t;
        return t * 2.0 * hopHeight;
    }

    float hopPhase(float pt) {
        if (hopTicksMax <= 0 || hopDelay > 0) return 0f;
        return 1f - MathHelper.lerp(pt, prevHopTicks, hopTicks) / hopTicksMax;
    }

    public boolean dead() {
        return leaving && fade <= 0f;
    }
}
