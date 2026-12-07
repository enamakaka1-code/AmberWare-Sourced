package amberware.modules.impl.render.trails;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;

public final class TrailPath {
    public record Sample(Vec3d pos, long time) {}

    public final ArrayDeque<Sample> samples = new ArrayDeque<>();
    public long lastSeen;

    public void sample(Entity entity, long now, long maxAgeMs, int maxSamples) {
        lastSeen = now;
        Vec3d at = entity.getEntityPos().add(0, entity.getHeight() * 0.45, 0);
        Sample last = samples.peekLast();
        if (last == null || last.pos.squaredDistanceTo(at) > 0.0025) samples.addLast(new Sample(at, now));
        while (!samples.isEmpty() && (now - samples.peekFirst().time > maxAgeMs || samples.size() > maxSamples)) samples.removeFirst();
    }

    public void expire(long now, long maxAgeMs) {
        while (!samples.isEmpty() && now - samples.peekFirst().time > maxAgeMs) samples.removeFirst();
    }
}
