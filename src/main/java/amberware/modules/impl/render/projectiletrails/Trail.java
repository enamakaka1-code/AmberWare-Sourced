package amberware.modules.impl.render.projectiletrails;

import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;
import java.util.Deque;

public final class Trail {
    public record Point(Vec3d pos, long time) {}

    public final Deque<Point> points = new ArrayDeque<>();
    public ProjectileEntity entity;
    public ProjectileKind kind = ProjectileKind.OTHER;
    public int color = 0xFFFFFFFF;
    public final int seed;
    public long endedAt;
    public boolean seen;

    public Trail(int seed) {
        this.seed = seed;
    }

    public void sample(Vec3d pos, long now) {
        Point last = points.peekLast();
        if (last != null && last.pos().squaredDistanceTo(pos) < 0.0025) return;
        points.addLast(new Point(pos, now));
    }

    public void trim(long now, long lifeMs) {
        while (!points.isEmpty() && now - points.peekFirst().time() > lifeMs) points.removeFirst();
        while (points.size() > 400) points.removeFirst();
    }
}
