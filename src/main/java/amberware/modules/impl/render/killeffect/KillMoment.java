package amberware.modules.impl.render.killeffect;

import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

public final class KillMoment {
    public final double x, y, z;
    public final float radius;
    public final float height;
    public final String style;
    public final long seed = ThreadLocalRandom.current().nextLong();
    public final long start = System.currentTimeMillis();
    public final int colourIndex = ThreadLocalRandom.current().nextInt(360);
    public float[][] shards;

    public float duration = 2.4f;
    public float progress;
    public float alpha;
    public float seconds;

    public KillMoment(Vec3d pos, float radius, float height, String style) {
        this.x = pos.x;
        this.y = pos.y;
        this.z = pos.z;
        this.radius = radius;
        this.height = height;
        this.style = style;
    }
}
