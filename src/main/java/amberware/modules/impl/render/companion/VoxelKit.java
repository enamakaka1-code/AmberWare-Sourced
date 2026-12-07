package amberware.modules.impl.render.companion;

import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;

public final class VoxelKit {
    public static final int WHITE = 0xFFF2F2F4;
    public static final int EYE = 0xFF0E0E12;

    private VoxelKit() {}

    public static void box(VertexConsumer b, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int c, float light) {
        box(b, m, x0, y0, z0, x1, y1, z1, c, light, 255);
    }

    public static void box(VertexConsumer b, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int c, float light, int alpha) {
        face(b, m, c, 1.00f * light, alpha, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
        face(b, m, c, 0.55f * light, alpha, x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0);
        face(b, m, c, 0.86f * light, alpha, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
        face(b, m, c, 0.86f * light, alpha, x0, y0, z1, x0, y1, z1, x1, y1, z1, x1, y0, z1);
        face(b, m, c, 0.72f * light, alpha, x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1);
        face(b, m, c, 0.72f * light, alpha, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
    }

    private static void face(VertexConsumer b, Matrix4f m, int c, float shade, int alpha,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        int r = Math.min(255, (int) ((c >> 16 & 0xFF) * shade));
        int g = Math.min(255, (int) ((c >> 8 & 0xFF) * shade));
        int bl = Math.min(255, (int) ((c & 0xFF) * shade));
        b.vertex(m, ax, ay, az).color(r, g, bl, alpha);
        b.vertex(m, bx, by, bz).color(r, g, bl, alpha);
        b.vertex(m, cx, cy, cz).color(r, g, bl, alpha);
        b.vertex(m, dx, dy, dz).color(r, g, bl, alpha);
    }

    public static void accessory(VertexConsumer b, Matrix4f m, String type, int c, float light, float top, float half, float front, float neckY) {
        switch (type) {
            case "Scarf" -> {
                box(b, m, -half - 0.4f, neckY - 1f, front - 0.1f, half + 0.4f, neckY + 1f, -front + 0.1f, c, light);
                box(b, m, half * 0.35f, neckY - 5.5f, front - 0.4f, half * 0.35f + 2.5f, neckY - 1f, front + 0.1f, c, light);
            }
            case "Party hat" -> {
                box(b, m, -3f, top, -3f, 3f, top + 2f, 3f, c, light);
                box(b, m, -2f, top + 2f, -2f, 2f, top + 4.5f, 2f, c, light);
                box(b, m, -1f, top + 4.5f, -1f, 1f, top + 7f, 1f, c, light);
                box(b, m, -0.6f, top + 7f, -0.6f, 0.6f, top + 8.4f, 0.6f, WHITE, light);
            }
            case "Crown" -> {
                float w = Math.min(half, 3.8f);
                box(b, m, -w, top, -w, w, top + 2f, w, c, light);
                for (float[] p : new float[][]{{-w, -w}, {w - 1.2f, -w}, {-w, w - 1.2f}, {w - 1.2f, w - 1.2f}}) {
                    box(b, m, p[0], top + 2f, p[1], p[0] + 1.2f, top + 4f, p[1] + 1.2f, c, light);
                }
            }
            case "Bow" -> {
                box(b, m, -3.2f, top, -0.8f, -0.6f, top + 2.2f, 0.8f, c, light);
                box(b, m, 0.6f, top, -0.8f, 3.2f, top + 2.2f, 0.8f, c, light);
                box(b, m, -0.6f, top + 0.4f, -0.6f, 0.6f, top + 1.8f, 0.6f, c, light);
            }
            default -> {
            }
        }
    }
}
