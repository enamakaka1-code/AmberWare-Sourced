package amberware.modules.impl.render.scanworld;

import net.minecraft.util.math.Vec3d;

public final class ScanWave {
    public final long start;
    public final boolean follow;
    public Vec3d center;

    public ScanWave(Vec3d center, long start, boolean follow) {
        this.center = center;
        this.start = start;
        this.follow = follow;
    }

    public float progress(long now, float durationSec) {
        return (now - start) / (Math.max(0.001f, durationSec) * 1000f);
    }

    public static float envelope(float progress, float tail) {
        if (progress <= 0f || progress >= 1f) return 0f;
        float in = Math.min(1f, progress / 0.08f);
        float fadeStart = 1f - Math.max(0.05f, Math.min(0.95f, tail));
        float out = progress < fadeStart ? 1f : 1f - (progress - fadeStart) / (1f - fadeStart);
        in = in * in * (3f - 2f * in);
        return in * out * out;
    }
}
