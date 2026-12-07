package amberware.modules.impl.render.dropbeacons;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

public final class BeaconShapes {
    private static final float TAU = (float) (Math.PI * 2);

    private BeaconShapes() {}

    public static void column(VertexConsumer buf, Matrix4f m, float x, float y, float z, float height, float radius,
                              float spin, int blades, int r, int g, int b, int alpha) {
        if (alpha <= 0 || height <= 0.01f) return;
        for (int i = 0; i < blades; i++) {
            float a = spin + (float) i / blades * (float) Math.PI;
            float dx = MathHelper.cos(a) * radius, dz = MathHelper.sin(a) * radius;
            buf.vertex(m, x - dx, y, z - dz).color(r, g, b, 0);
            buf.vertex(m, x, y, z).color(r, g, b, alpha);
            buf.vertex(m, x, y + height, z).color(r, g, b, 0);
            buf.vertex(m, x - dx, y + height, z - dz).color(r, g, b, 0);

            buf.vertex(m, x, y, z).color(r, g, b, alpha);
            buf.vertex(m, x + dx, y, z + dz).color(r, g, b, 0);
            buf.vertex(m, x + dx, y + height, z + dz).color(r, g, b, 0);
            buf.vertex(m, x, y + height, z).color(r, g, b, 0);
        }
    }

    public static void spiral(VertexConsumer buf, Matrix4f m, float x, float y, float z, float height, float radius,
                              float time, int r, int g, int b, int alpha) {
        if (alpha <= 0) return;
        int steps = 48;
        float ribbon = Math.max(0.04f, height / steps * 1.6f);
        for (int strand = 0; strand < 2; strand++) {
            float offset = strand * (float) Math.PI;
            for (int i = 0; i < steps; i++) {
                float t0 = (float) i / steps, t1 = (float) (i + 1) / steps;
                float a0 = offset + t0 * 9f + time * 2.2f, a1 = offset + t1 * 9f + time * 2.2f;
                float r0 = radius * (1f - t0 * 0.55f), r1 = radius * (1f - t1 * 0.55f);
                int al0 = (int) (alpha * (1f - t0)), al1 = (int) (alpha * (1f - t1));
                float x0 = x + MathHelper.cos(a0) * r0, z0 = z + MathHelper.sin(a0) * r0;
                float x1 = x + MathHelper.cos(a1) * r1, z1 = z + MathHelper.sin(a1) * r1;
                float y0 = y + t0 * height, y1 = y + t1 * height;
                buf.vertex(m, x0, y0, z0).color(r, g, b, al0);
                buf.vertex(m, x0, y0 + ribbon, z0).color(r, g, b, al0 / 3);
                buf.vertex(m, x1, y1 + ribbon, z1).color(r, g, b, al1 / 3);
                buf.vertex(m, x1, y1, z1).color(r, g, b, al1);
            }
        }
    }

    public static void ring(VertexConsumer buf, Matrix4f m, float x, float y, float z, float radius, float width,
                            int r, int g, int b, int alpha) {
        if (alpha <= 0 || radius <= 0.01f) return;
        int segments = 48;
        float inner = Math.max(0f, radius - width), outer = radius + width;
        for (int i = 0; i < segments; i++) {
            float a0 = (float) i / segments * TAU, a1 = (float) (i + 1) / segments * TAU;
            float c0 = MathHelper.cos(a0), s0 = MathHelper.sin(a0), c1 = MathHelper.cos(a1), s1 = MathHelper.sin(a1);
            buf.vertex(m, x + c0 * inner, y, z + s0 * inner).color(r, g, b, 0);
            buf.vertex(m, x + c0 * radius, y, z + s0 * radius).color(r, g, b, alpha);
            buf.vertex(m, x + c1 * radius, y, z + s1 * radius).color(r, g, b, alpha);
            buf.vertex(m, x + c1 * inner, y, z + s1 * inner).color(r, g, b, 0);

            buf.vertex(m, x + c0 * radius, y, z + s0 * radius).color(r, g, b, alpha);
            buf.vertex(m, x + c0 * outer, y, z + s0 * outer).color(r, g, b, 0);
            buf.vertex(m, x + c1 * outer, y, z + s1 * outer).color(r, g, b, 0);
            buf.vertex(m, x + c1 * radius, y, z + s1 * radius).color(r, g, b, alpha);
        }
    }

    public static void crystal(VertexConsumer buf, Matrix4f m, float x, float y, float z, float size, float spin,
                               int r, int g, int b, int alpha) {
        if (alpha <= 0) return;
        float top = y + size * 1.3f, bottom = y - size * 1.3f;
        for (int i = 0; i < 4; i++) {
            float a0 = spin + i * (float) (Math.PI / 2), a1 = a0 + (float) (Math.PI / 2);
            float x0 = x + MathHelper.cos(a0) * size, z0 = z + MathHelper.sin(a0) * size;
            float x1 = x + MathHelper.cos(a1) * size, z1 = z + MathHelper.sin(a1) * size;
            int face = (int) (alpha * (0.55f + 0.45f * ((i & 1) == 0 ? 1f : 0.6f)));
            tri(buf, m, x, top, z, x0, y, z0, x1, y, z1, r, g, b, face);
            tri(buf, m, x, bottom, z, x1, y, z1, x0, y, z0, r, g, b, face / 2);
        }
    }

    private static void tri(VertexConsumer buf, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz,
                            float cx, float cy, float cz, int r, int g, int b, int alpha) {
        buf.vertex(m, ax, ay, az).color(r, g, b, alpha);
        buf.vertex(m, bx, by, bz).color(r, g, b, alpha);
        buf.vertex(m, cx, cy, cz).color(r, g, b, alpha);
        buf.vertex(m, cx, cy, cz).color(r, g, b, alpha);
    }
}
