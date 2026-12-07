package amberware.modules.impl.render.cosmetics;

import amberware.util.render.fx.FxColor;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;

public final class Mesh {
    private final VertexConsumer vc;
    private final Matrix4f matrix;

    public Mesh(VertexConsumer vc, MatrixStack.Entry entry) {
        this.vc = vc;
        this.matrix = entry.getPositionMatrix();
    }

    public Mesh(VertexConsumer vc, Matrix4f matrix) {
        this.vc = vc;
        this.matrix = matrix;
    }

    public Mesh vertex(float x, float y, float z, int color) {
        vc.vertex(matrix, x, y, z).color(color);
        return this;
    }

    public void tri(float ax, float ay, float az, int ca, float bx, float by, float bz, int cb, float cx, float cy, float cz, int cc) {
        vertex(ax, ay, az, ca);
        vertex(bx, by, bz, cb);
        vertex(cx, cy, cz, cc);
    }

    public void quad(float ax, float ay, float az, int ca, float bx, float by, float bz, int cb,
                     float cx, float cy, float cz, int cc, float dx, float dy, float dz, int cd) {
        tri(ax, ay, az, ca, bx, by, bz, cb, cx, cy, cz, cc);
        tri(ax, ay, az, ca, cx, cy, cz, cc, dx, dy, dz, cd);
    }

    public void line(float ax, float ay, float az, int ca, float bx, float by, float bz, int cb) {
        vertex(ax, ay, az, ca);
        vertex(bx, by, bz, cb);
    }

    public void ring(float y, float inner, float outer, int segments, float rotation, RingColor inside, RingColor outside) {
        for (int i = 0; i < segments; i++) {
            float a0 = rotation + i * (float) (Math.PI * 2) / segments;
            float a1 = rotation + (i + 1) * (float) (Math.PI * 2) / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            int in0 = inside.at(i), in1 = inside.at(i + 1), out0 = outside.at(i), out1 = outside.at(i + 1);
            quad(c0 * inner, y, s0 * inner, in0, c0 * outer, y, s0 * outer, out0,
                    c1 * outer, y, s1 * outer, out1, c1 * inner, y, s1 * inner, in1);
        }
    }

    public void disc(float y, float radius, int segments, int center, int rim) {
        for (int i = 0; i < segments; i++) {
            float a0 = i * (float) (Math.PI * 2) / segments;
            float a1 = (i + 1) * (float) (Math.PI * 2) / segments;
            tri(0, y, 0, center, (float) Math.cos(a0) * radius, y, (float) Math.sin(a0) * radius, rim,
                    (float) Math.cos(a1) * radius, y, (float) Math.sin(a1) * radius, rim);
        }
    }

    public void beam(float ax, float ay, float az, float bx, float by, float bz, float width, int ca, int cb) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-5f) return;
        dx /= len;
        dy /= len;
        dz /= len;
        float ux = Math.abs(dy) < 0.9f ? 0 : 1, uy = Math.abs(dy) < 0.9f ? 1 : 0, uz = 0;
        float px = dy * uz - dz * uy, py = dz * ux - dx * uz, pz = dx * uy - dy * ux;
        float pl = (float) Math.sqrt(px * px + py * py + pz * pz);
        px = px / pl * width * 0.5f;
        py = py / pl * width * 0.5f;
        pz = pz / pl * width * 0.5f;
        float qx = dy * pz - dz * py, qy = dz * px - dx * pz, qz = dx * py - dy * px;
        quad(ax - px, ay - py, az - pz, ca, ax + px, ay + py, az + pz, ca, bx + px, by + py, bz + pz, cb, bx - px, by - py, bz - pz, cb);
        quad(ax - qx, ay - qy, az - qz, ca, ax + qx, ay + qy, az + qz, ca, bx + qx, by + qy, bz + qz, cb, bx - qx, by - qy, bz - qz, cb);
    }

    public void sparkle(float x, float y, float z, float size, int color) {
        int edge = FxColor.replAlpha(color, 0);
        float s = size, t = size * 0.25f;
        quad(x - s, y, z, edge, x, y + t, z, color, x + s, y, z, edge, x, y - t, z, color);
        quad(x, y - s, z, edge, x + t, y, z, color, x, y + s, z, edge, x - t, y, z, color);
        quad(x, y, z - s, edge, x, y + t, z, color, x, y, z + s, edge, x, y - t, z, color);
    }

    @FunctionalInterface
    public interface RingColor {
        int at(int segment);

        static RingColor of(int color) {
            return i -> color;
        }
    }
}
