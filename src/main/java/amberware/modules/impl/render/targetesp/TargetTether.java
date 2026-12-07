package amberware.modules.impl.render.targetesp;

import amberware.modules.impl.render.combatfx.CombatDraw;
import amberware.modules.impl.render.combatfx.CombatLayers;
import amberware.modules.impl.render.combatfx.CombatTextures;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

final class TargetTether {
    private TargetTether() {}

    static void render(TargetFrame f, float speed, float arcHeight, int pulses) {
        double sx = f.selfX, sy = f.selfY, sz = f.selfZ;
        double ex = f.x, ey = f.y + f.height * 0.55f, ez = f.z;
        double dx = ex - sx, dy = ey - sy, dz = ez - sz;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 0.4) return;
        double lift = dist * 0.22 * arcHeight;
        double cx = (sx + ex) * 0.5, cy = (sy + ey) * 0.5 + lift, cz = (sz + ez) * 0.5;

        int segs = Math.max(8, f.count(28));
        Matrix4f m = f.matrices.peek().getPositionMatrix();
        VertexConsumer beam = f.buffers.getBuffer(CombatLayers.glow(f.walls));
        float[] prev = point(sx, sy, sz, cx, cy, cz, ex, ey, ez, 0.0f);
        float wobble = 0.03f + 0.12f * f.hurt;
        for (int i = 1; i <= segs; i++) {
            float t = (float) i / segs;
            float[] p = point(sx, sy, sz, cx, cy, cz, ex, ey, ez, t);
            float w = MathHelper.sin(t * (float) Math.PI) * wobble * MathHelper.sin(f.time * 9.0f + t * 14.0f);
            p[1] += w;
            float width0 = MathHelper.lerp((float) (i - 1) / segs, 0.03f, 0.09f);
            float width1 = MathHelper.lerp(t, 0.03f, 0.09f);
            int c0 = f.colour((i - 1) * 360 / segs, 0.75f), c1 = f.colour(i * 360 / segs, 0.75f);
            CombatDraw.ribbon(beam, m, prev[0], prev[1], prev[2], p[0], p[1], p[2], (width0 + width1) * 0.5f, c0, c1);
            CombatDraw.ribbon(beam, m, prev[0], prev[1], prev[2], p[0], p[1], p[2], (width0 + width1) * 2.2f,
                    f.colour((i - 1) * 360 / segs, 0.12f), f.colour(i * 360 / segs, 0.12f));
            prev = p;
        }

        VertexConsumer dots = f.buffers.getBuffer(CombatLayers.sprite(CombatTextures.GLOW_DOT, f.walls));
        VertexConsumer glow = f.buffers.getBuffer(CombatLayers.sprite(CombatTextures.GLOW_SOFT, f.walls));
        for (int k = 0; k < pulses; k++) {
            float t = (f.time * 0.55f * speed + (float) k / pulses) % 1.0f;
            float[] p = point(sx, sy, sz, cx, cy, cz, ex, ey, ez, t);
            float fade = MathHelper.sin(t * (float) Math.PI);
            CombatDraw.sprite(dots, f.matrices, p[0], p[1], p[2], 0.22f, 0.0f, f.colour(k * 90, fade));
            CombatDraw.sprite(glow, f.matrices, p[0], p[1], p[2], 0.9f, 0.0f, f.colour(k * 90, fade * 0.35f));
        }
        float pulse = 0.85f + 0.15f * MathHelper.sin(f.time * 6.0f);
        CombatDraw.sprite(glow, f.matrices, ex, ey, ez, (0.9f + f.lock) * pulse, 0.0f, f.colour(0, 0.45f));
    }

    private static float[] point(double sx, double sy, double sz, double cx, double cy, double cz,
                                 double ex, double ey, double ez, float t) {
        double u = 1.0 - t;
        return new float[]{
                (float) (u * u * sx + 2 * u * t * cx + t * t * ex),
                (float) (u * u * sy + 2 * u * t * cy + t * t * ey),
                (float) (u * u * sz + 2 * u * t * cz + t * t * ez)
        };
    }
}
