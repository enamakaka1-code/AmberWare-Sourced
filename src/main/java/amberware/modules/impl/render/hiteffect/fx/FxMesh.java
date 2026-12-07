package amberware.modules.impl.render.hiteffect.fx;

import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

public final class FxMesh {
    public static final int GLOW = 0, STREAK = 1, RING = 2, RIBBON = 3, FLARE = 4, BOLT = 5, DROP = 6, SPLAT = 7;
    public static final int VERTEX_SIZE = 32;

    private ByteBuffer data = MemoryUtil.memAlloc(VERTEX_SIZE * 6 * 512);
    private int vertices;

    private double camX, camY, camZ;
    private final Vector3f right = new Vector3f(1, 0, 0);
    private final Vector3f up = new Vector3f(0, 1, 0);
    private final Vector3f forward = new Vector3f(0, 0, 1);

    public void begin(double cameraX, double cameraY, double cameraZ, Vector3fc right, Vector3fc up, Vector3fc forward) {
        data.clear();
        vertices = 0;
        camX = cameraX;
        camY = cameraY;
        camZ = cameraZ;
        this.right.set(right);
        this.up.set(up);
        this.forward.set(forward);
    }

    public Vector3fc right() {
        return right;
    }

    public Vector3fc up() {
        return up;
    }

    public Vector3fc forward() {
        return forward;
    }

    public int vertexCount() {
        return vertices;
    }

    public ByteBuffer finish() {
        ByteBuffer out = data.duplicate();
        out.flip();
        return out;
    }

    public void free() {
        if (data != null) {
            MemoryUtil.memFree(data);
            data = null;
        }
    }

    public void billboard(double x, double y, double z, float width, float height, float rotationDeg,
                          int argb, int shape, float p1, float p2, float p3) {
        double rad = Math.toRadians(rotationDeg);
        float cos = (float) Math.cos(rad), sin = (float) Math.sin(rad);
        float hw = width / 2f, hh = height / 2f;
        float rx = (right.x * cos + up.x * sin) * hw, ry = (right.y * cos + up.y * sin) * hw, rz = (right.z * cos + up.z * sin) * hw;
        float ux = (-right.x * sin + up.x * cos) * hh, uy = (-right.y * sin + up.y * cos) * hh, uz = (-right.z * sin + up.z * cos) * hh;
        float cx = (float) (x - camX), cy = (float) (y - camY), cz = (float) (z - camZ);
        quad(cx - rx - ux, cy - ry - uy, cz - rz - uz, -1, -1,
                cx + rx - ux, cy + ry - uy, cz + rz - uz, 1, -1,
                cx + rx + ux, cy + ry + uy, cz + rz + uz, 1, 1,
                cx - rx + ux, cy - ry + uy, cz - rz + uz, -1, 1,
                argb, shape, p1, p2, p3);
    }

    public void streak(double ax, double ay, double az, double bx, double by, double bz, float width,
                       int argb, int shape, float p1, float p2, float p3) {
        float x0 = (float) (ax - camX), y0 = (float) (ay - camY), z0 = (float) (az - camZ);
        float x1 = (float) (bx - camX), y1 = (float) (by - camY), z1 = (float) (bz - camZ);
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float mx = (x0 + x1) * 0.5f, my = (y0 + y1) * 0.5f, mz = (z0 + z1) * 0.5f;
        float sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
        float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1e-6f) {
            sx = up.x;
            sy = up.y;
            sz = up.z;
            len = 1f;
        }
        float k = width / 2f / len;
        sx *= k;
        sy *= k;
        sz *= k;
        quad(x0 - sx, y0 - sy, z0 - sz, -1, -1,
                x1 - sx, y1 - sy, z1 - sz, 1, -1,
                x1 + sx, y1 + sy, z1 + sz, 1, 1,
                x0 + sx, y0 + sy, z0 + sz, -1, 1,
                argb, shape, p1, p2, p3);
    }

    public void ground(double x, double y, double z, float halfSize, float rotationDeg,
                       int argb, int shape, float p1, float p2, float p3) {
        double rad = Math.toRadians(rotationDeg);
        float c = (float) Math.cos(rad) * halfSize, s = (float) Math.sin(rad) * halfSize;
        float cx = (float) (x - camX), cy = (float) (y - camY), cz = (float) (z - camZ);
        quad(cx - c + s, cy, cz - s - c, -1, -1,
                cx + c + s, cy, cz + s - c, 1, -1,
                cx + c - s, cy, cz + s + c, 1, 1,
                cx - c - s, cy, cz - s + c, -1, 1,
                argb, shape, p1, p2, p3);
    }

    public void quadWorld(double x0, double y0, double z0, float u0, float v0,
                          double x1, double y1, double z1, float u1, float v1,
                          double x2, double y2, double z2, float u2, float v2,
                          double x3, double y3, double z3, float u3, float v3,
                          int argb, int shape, float p1, float p2, float p3) {
        quad((float) (x0 - camX), (float) (y0 - camY), (float) (z0 - camZ), u0, v0,
                (float) (x1 - camX), (float) (y1 - camY), (float) (z1 - camZ), u1, v1,
                (float) (x2 - camX), (float) (y2 - camY), (float) (z2 - camZ), u2, v2,
                (float) (x3 - camX), (float) (y3 - camY), (float) (z3 - camZ), u3, v3,
                argb, shape, p1, p2, p3);
    }

    private void quad(float x0, float y0, float z0, float u0, float v0,
                      float x1, float y1, float z1, float u1, float v1,
                      float x2, float y2, float z2, float u2, float v2,
                      float x3, float y3, float z3, float u3, float v3,
                      int argb, int shape, float p1, float p2, float p3) {
        if ((argb >>> 24) == 0) return;
        ensure(6);
        vertex(x0, y0, z0, u0, v0, argb, shape, p1, p2, p3);
        vertex(x1, y1, z1, u1, v1, argb, shape, p1, p2, p3);
        vertex(x2, y2, z2, u2, v2, argb, shape, p1, p2, p3);
        vertex(x0, y0, z0, u0, v0, argb, shape, p1, p2, p3);
        vertex(x2, y2, z2, u2, v2, argb, shape, p1, p2, p3);
        vertex(x3, y3, z3, u3, v3, argb, shape, p1, p2, p3);
    }

    private void vertex(float x, float y, float z, float u, float v, int argb, int shape, float p1, float p2, float p3) {
        ByteBuffer b = data;
        b.putFloat(x).putFloat(y).putFloat(z);
        b.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
        b.putFloat(u).putFloat(v);
        b.putShort((short) shape).putShort(param(p1));
        b.putShort(param(p2)).putShort(param(p3));
        vertices++;
    }

    private static short param(float value) {
        return (short) Math.max(-32767, Math.min(32767, Math.round(value * 1000f)));
    }

    private void ensure(int more) {
        int needed = (vertices + more) * VERTEX_SIZE;
        if (needed <= data.capacity()) return;
        int position = data.position();
        data = MemoryUtil.memRealloc(data, Math.max(needed, data.capacity() * 2));
        data.limit(data.capacity());
        data.position(position);
    }
}
