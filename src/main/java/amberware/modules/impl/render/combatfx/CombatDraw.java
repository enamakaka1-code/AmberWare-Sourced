package amberware.modules.impl.render.combatfx;

import amberware.util.render.fx.FxColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

public final class CombatDraw {
    private CombatDraw() {}

    public static final float TAU = (float) (Math.PI * 2.0);

    public static void billboard(MatrixStack matrices, double x, double y, double z) {
        Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
        matrices.push();
        matrices.translate(x, y, z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-camera.getYaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
    }

    public static void sprite(VertexConsumer buf, Matrix4f m, float size, int c1, int c2, int c3, int c4) {
        float h = size * 0.5f;
        buf.vertex(m, -h, -h, 0.0f).texture(0.0f, 1.0f).color(c1);
        buf.vertex(m, h, -h, 0.0f).texture(1.0f, 1.0f).color(c2);
        buf.vertex(m, h, h, 0.0f).texture(1.0f, 0.0f).color(c3);
        buf.vertex(m, -h, h, 0.0f).texture(0.0f, 0.0f).color(c4);
    }

    public static void sprite(VertexConsumer buf, Matrix4f m, float size, int colour) {
        sprite(buf, m, size, colour, colour, colour, colour);
    }

    public static void sprite(VertexConsumer buf, MatrixStack matrices, double x, double y, double z, float size, float roll, int colour) {
        billboard(matrices, x, y, z);
        if (roll != 0.0f) matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
        sprite(buf, matrices.peek().getPositionMatrix(), size, colour);
        matrices.pop();
    }

    public static void ring(VertexConsumer buf, Matrix4f m, float x, float y, float z, float radius, float width, int colour, int segments) {
        if (FxColor.alpha(colour) == 0 || radius <= 0.0f) return;
        int clear = FxColor.replAlpha(colour, 0);
        float inner = Math.max(0.0f, radius - width);
        for (int i = 0; i < segments; i++) {
            float a0 = (float) i / segments * TAU, a1 = (float) (i + 1) / segments * TAU;
            float c0 = MathHelper.cos(a0), s0 = MathHelper.sin(a0), c1 = MathHelper.cos(a1), s1 = MathHelper.sin(a1);
            buf.vertex(m, x + c0 * inner, y, z + s0 * inner).color(clear);
            buf.vertex(m, x + c0 * radius, y, z + s0 * radius).color(colour);
            buf.vertex(m, x + c1 * radius, y, z + s1 * radius).color(colour);
            buf.vertex(m, x + c1 * inner, y, z + s1 * inner).color(clear);
        }
    }

    public static void disc(VertexConsumer buf, Matrix4f m, float x, float y, float z, float radius, int colour, int segments) {
        if (FxColor.alpha(colour) == 0 || radius <= 0.0f) return;
        int clear = FxColor.replAlpha(colour, 0);
        for (int i = 0; i < segments; i++) {
            float a0 = (float) i / segments * TAU, a1 = (float) (i + 1) / segments * TAU;
            buf.vertex(m, x, y, z).color(colour);
            buf.vertex(m, x + MathHelper.cos(a0) * radius, y, z + MathHelper.sin(a0) * radius).color(clear);
            buf.vertex(m, x + MathHelper.cos(a1) * radius, y, z + MathHelper.sin(a1) * radius).color(clear);
            buf.vertex(m, x, y, z).color(colour);
        }
    }

    public static void column(VertexConsumer buf, Matrix4f m, float x, float y, float z, float radius, float height,
                              int bottom, int top, int segments) {
        for (int i = 0; i < segments; i++) {
            float a0 = (float) i / segments * TAU, a1 = (float) (i + 1) / segments * TAU;
            float x0 = x + MathHelper.cos(a0) * radius, z0 = z + MathHelper.sin(a0) * radius;
            float x1 = x + MathHelper.cos(a1) * radius, z1 = z + MathHelper.sin(a1) * radius;
            buf.vertex(m, x0, y, z0).color(bottom);
            buf.vertex(m, x1, y, z1).color(bottom);
            buf.vertex(m, x1, y + height, z1).color(top);
            buf.vertex(m, x0, y + height, z0).color(top);
        }
    }

    public static void line(VertexConsumer buf, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int c0, int c1) {
        buf.vertex(m, x0, y0, z0).color(c0);
        buf.vertex(m, x1, y1, z1).color(c1);
    }

    public static void cube(VertexConsumer buf, Matrix4f m, float s, int colour) {
        box(buf, m, -s, -s, -s, s, s, s, colour);
    }

    public static void box(VertexConsumer buf, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int colour) {
        quad(buf, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, colour);
        quad(buf, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, colour);
        quad(buf, m, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, colour);
        quad(buf, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, colour);
        quad(buf, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, colour);
        quad(buf, m, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, colour);
    }

    public static void boxEdges(VertexConsumer buf, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int colour) {
        float[] xs = {x0, x1}, ys = {y0, y1}, zs = {z0, z1};
        for (int a = 0; a < 2; a++) {
            for (int b = 0; b < 2; b++) {
                line(buf, m, x0, ys[a], zs[b], x1, ys[a], zs[b], colour, colour);
                line(buf, m, xs[a], y0, zs[b], xs[a], y1, zs[b], colour, colour);
                line(buf, m, xs[a], ys[b], z0, xs[a], ys[b], z1, colour, colour);
            }
        }
    }

    public static void cubeEdges(VertexConsumer buf, Matrix4f m, float s, int colour) {
        boxEdges(buf, m, -s, -s, -s, s, s, s, colour);
    }

    public static void quad(VertexConsumer buf, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz,
                            float cx, float cy, float cz, float dx, float dy, float dz, int colour) {
        buf.vertex(m, ax, ay, az).color(colour);
        buf.vertex(m, bx, by, bz).color(colour);
        buf.vertex(m, cx, cy, cz).color(colour);
        buf.vertex(m, dx, dy, dz).color(colour);
    }

    public static void ribbon(VertexConsumer buf, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1,
                              float width, int c0, int c1) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float mx = -(x0 + x1) * 0.5f, my = -(y0 + y1) * 0.5f, mz = -(z0 + z1) * 0.5f;
        float sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
        float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1.0e-5f) return;
        float k = width * 0.5f / len;
        sx *= k;
        sy *= k;
        sz *= k;
        buf.vertex(m, x0 - sx, y0 - sy, z0 - sz).color(c0);
        buf.vertex(m, x0 + sx, y0 + sy, z0 + sz).color(c0);
        buf.vertex(m, x1 + sx, y1 + sy, z1 + sz).color(c1);
        buf.vertex(m, x1 - sx, y1 - sy, z1 - sz).color(c1);
    }

    public static float smooth(float t) {
        t = MathHelper.clamp(t, 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    public static float envelope(float progress, float in, float outStart) {
        float fadeIn = in <= 0.0f ? 1.0f : smooth(progress / in);
        float fadeOut = progress <= outStart ? 1.0f : smooth(1.0f - (progress - outStart) / Math.max(1.0e-4f, 1.0f - outStart));
        return fadeIn * fadeOut;
    }
}
