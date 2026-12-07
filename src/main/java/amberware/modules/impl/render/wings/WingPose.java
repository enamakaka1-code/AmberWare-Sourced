package amberware.modules.impl.render.wings;

import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;

final class WingPose {
    private static final class State {
        float phase;
        float tempo = 1f;
        float glide;
        long last;
    }

    private final Map<Integer, State> states = new HashMap<>();
    private long lastSweep;

    float sweep, elevation, flapPhase;

    void update(int id, LivingEntity entity, boolean gliding, float baseSpeed, float amount, boolean react,
                float restSweep, float elevationAmount) {
        long now = System.nanoTime();
        State s = states.computeIfAbsent(id, k -> new State());
        float dt = s.last == 0 ? 0f : Math.min(0.1f, (now - s.last) / 1e9f);
        s.last = now;

        float boost = 0f;
        if (react && entity != null) {
            Vec3d v = entity.getVelocity();
            boost += MathHelper.clamp((float) (v.horizontalLength() / 0.28), 0f, 1.2f);
            if (!entity.isOnGround() && v.y < -0.25) boost += MathHelper.clamp((float) (-v.y / 0.6), 0f, 1.5f);
        }
        float k = 1f - (float) Math.exp(-dt * 4f);
        s.tempo += ((1f + boost) - s.tempo) * k;
        s.glide += ((gliding ? 1f : 0f) - s.glide) * (1f - (float) Math.exp(-dt * 6f));
        s.phase = (s.phase + dt * baseSpeed * s.tempo * MathHelper.TAU) % (MathHelper.TAU * 64f);

        float flap = MathHelper.sin(s.phase);
        float flapSweep = restSweep - amount * flap;
        float flapElev = elevationAmount * (0.35f + 0.65f * MathHelper.cos(s.phase)) * (amount / 30f);
        float glideSweep = 6f + MathHelper.sin(s.phase * 0.35f) * 2f;
        float glideElev = 3f;
        sweep = MathHelper.lerp(s.glide, flapSweep, glideSweep);
        elevation = MathHelper.lerp(s.glide, flapElev, glideElev);
        flapPhase = s.phase;

        if (now - lastSweep > 10_000_000_000L) {
            lastSweep = now;
            states.values().removeIf(st -> now - st.last > 10_000_000_000L);
        }
    }
}
