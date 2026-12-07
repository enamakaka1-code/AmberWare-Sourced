package amberware.modules.impl.render.projectiletrails;

import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class TrailRibbon {
    private TrailRibbon() {}

    public static void ribbon(VertexConsumer buf, Matrix4f m, Vector3f[] p, float[] fade, int n, float width,
                              int r, int g, int b, float alpha, int dashes, float dashShift) {
        Vector3f side0 = new Vector3f(), side1 = new Vector3f();
        for (int i = 0; i < n - 1; i++) {
            if (dashes > 0 && (((int) Math.floor((i + dashShift) / dashes)) & 1) == 1) continue;
            side(p, n, i, side0);
            side(p, n, i + 1, side1);
            float w0 = width * taper(i, n), w1 = width * taper(i + 1, n);
            int a0 = (int) (255 * alpha * fade[i]), a1 = (int) (255 * alpha * fade[i + 1]);
            if (a0 <= 0 && a1 <= 0) continue;
            Vector3f a = p[i], c = p[i + 1];
            buf.vertex(m, a.x - side0.x * w0, a.y - side0.y * w0, a.z - side0.z * w0).color(r, g, b, a0);
            buf.vertex(m, a.x + side0.x * w0, a.y + side0.y * w0, a.z + side0.z * w0).color(r, g, b, a0);
            buf.vertex(m, c.x + side1.x * w1, c.y + side1.y * w1, c.z + side1.z * w1).color(r, g, b, a1);
            buf.vertex(m, c.x - side1.x * w1, c.y - side1.y * w1, c.z - side1.z * w1).color(r, g, b, a1);
        }
    }

    public static void helix(VertexConsumer buf, Matrix4f m, Vector3f[] p, float[] fade, int n, float radius,
                             float strand, float phase, int r, int g, int b, float alpha) {
        Vector3f side = new Vector3f(), up = new Vector3f(), dir = new Vector3f();
        Vector3f[] offsetPoints = new Vector3f[n];
        for (int k = 0; k < 2; k++) {
            for (int i = 0; i < n; i++) {
                side(p, n, i, side);
                direction(p, n, i, dir);
                up.set(side).cross(dir).normalize();
                float angle = phase + i * 0.55f + k * (float) Math.PI;
                float rad = radius * taper(i, n);
                offsetPoints[i] = new Vector3f(p[i])
                        .add(side.x * (float) Math.cos(angle) * rad, side.y * (float) Math.cos(angle) * rad, side.z * (float) Math.cos(angle) * rad)
                        .add(up.x * (float) Math.sin(angle) * rad, up.y * (float) Math.sin(angle) * rad, up.z * (float) Math.sin(angle) * rad);
            }
            ribbon(buf, m, offsetPoints, fade, n, strand, r, g, b, alpha, 0, 0f);
        }
    }

    public static void comet(VertexConsumer buf, Matrix4f m, Vector3f[] p, float[] fade, int n, float size, int step,
                             int r, int g, int b, float alpha) {
        Vector3f right = new Vector3f(), up = new Vector3f(), toCam = new Vector3f();
        for (int i = n - 1; i >= 0; i -= Math.max(1, step)) {
            Vector3f c = p[i];
            toCam.set(c).negate();
            if (toCam.lengthSquared() < 1e-6f) continue;
            toCam.normalize();
            right.set(toCam).cross(0f, 1f, 0f);
            if (right.lengthSquared() < 1e-6f) right.set(1f, 0f, 0f);
            right.normalize();
            up.set(right).cross(toCam).normalize();
            float s = size * (0.25f + 0.75f * taper(i, n));
            int a = (int) (255 * alpha * fade[i]);
            if (a <= 0) continue;
            float rx = right.x * s, ry = right.y * s, rz = right.z * s, ux = up.x * s, uy = up.y * s, uz = up.z * s;
            quad(buf, m, c.x, c.y, c.z, c.x + rx, c.y + ry, c.z + rz, c.x + ux, c.y + uy, c.z + uz, r, g, b, a);
            quad(buf, m, c.x, c.y, c.z, c.x + ux, c.y + uy, c.z + uz, c.x - rx, c.y - ry, c.z - rz, r, g, b, a);
            quad(buf, m, c.x, c.y, c.z, c.x - rx, c.y - ry, c.z - rz, c.x - ux, c.y - uy, c.z - uz, r, g, b, a);
            quad(buf, m, c.x, c.y, c.z, c.x - ux, c.y - uy, c.z - uz, c.x + rx, c.y + ry, c.z + rz, r, g, b, a);
        }
    }

    private static void quad(VertexConsumer buf, Matrix4f m, float cx, float cy, float cz, float ax, float ay, float az,
                             float bx, float by, float bz, int r, int g, int b, int alpha) {
        buf.vertex(m, cx, cy, cz).color(r, g, b, alpha);
        buf.vertex(m, ax, ay, az).color(r, g, b, 0);
        buf.vertex(m, bx, by, bz).color(r, g, b, 0);
        buf.vertex(m, cx, cy, cz).color(r, g, b, alpha);
    }

    private static float taper(int i, int n) {
        float t = n <= 1 ? 1f : (float) i / (n - 1);
        return (float) Math.sqrt(t);
    }

    private static void direction(Vector3f[] p, int n, int i, Vector3f out) {
        Vector3f a = p[Math.max(0, i - 1)], b = p[Math.min(n - 1, i + 1)];
        out.set(b).sub(a);
        if (out.lengthSquared() < 1e-8f) out.set(0f, 1f, 0f);
        out.normalize();
    }

    private static void side(Vector3f[] p, int n, int i, Vector3f out) {
        Vector3f dir = new Vector3f();
        direction(p, n, i, dir);
        Vector3f toCam = new Vector3f(p[i]).negate();
        out.set(dir).cross(toCam);
        if (out.lengthSquared() < 1e-8f) out.set(1f, 0f, 0f);
        out.normalize();
    }
}
