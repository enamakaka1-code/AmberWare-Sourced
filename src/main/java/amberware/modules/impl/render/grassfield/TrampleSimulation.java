package amberware.modules.impl.render.grassfield;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

public final class TrampleSimulation {
    public static final int SIZE = 128;
    public static final float CELL = 0.5f;
    public static final float SPAN = SIZE * CELL;

    private static final float STIFFNESS = 52f;
    private static final float DAMPING = 7.2f;
    private static final float MAX_ANGLE = 2f;
    private float recoveryPerSecond = 1f / 8f;

    public record Body(double x, double y, double z, double velocityX, double velocityZ, float radius, boolean grounded) {
    }

    private final float[] bendX = new float[SIZE * SIZE];
    private final float[] bendZ = new float[SIZE * SIZE];
    private final float[] velX = new float[SIZE * SIZE];
    private final float[] velZ = new float[SIZE * SIZE];
    private final float[] targetX = new float[SIZE * SIZE];
    private final float[] targetZ = new float[SIZE * SIZE];
    private final float[] flat = new float[SIZE * SIZE];
    private final float[] flatX = new float[SIZE * SIZE];
    private final float[] flatZ = new float[SIZE * SIZE];

    private ByteBuffer pixels;
    private int originX = Integer.MIN_VALUE;
    private int originZ = Integer.MIN_VALUE;
    private boolean active;
    private boolean uploadedIdle;

    public ByteBuffer update(double cameraX, double cameraZ, List<Body> bodies, float dt) {
        if (pixels == null) pixels = MemoryUtil.memAlloc(SIZE * SIZE * 4);
        scroll((int) Math.floor(cameraX / CELL) - SIZE / 2, (int) Math.floor(cameraZ / CELL) - SIZE / 2);

        if (dt <= 0f) return null;
        boolean forced = applyBodies(bodies, dt);
        if (!active && !forced) {
            if (uploadedIdle) return null;
            uploadedIdle = true;
            return encode();
        }
        uploadedIdle = false;
        integrate(Math.min(dt, 0.1f));
        return encode();
    }

    private boolean applyBodies(List<Body> bodies, float dt) {
        if (bodies.isEmpty()) return false;
        Arrays.fill(targetX, 0f);
        Arrays.fill(targetZ, 0f);
        boolean any = false;

        for (Body body : bodies) {
            float reach = body.radius() + 0.8f;
            int minX = (int) Math.floor((body.x() - reach) / CELL);
            int maxX = (int) Math.floor((body.x() + reach) / CELL);
            int minZ = (int) Math.floor((body.z() - reach) / CELL);
            int maxZ = (int) Math.floor((body.z() + reach) / CELL);
            minX = Math.max(minX, originX);
            minZ = Math.max(minZ, originZ);
            maxX = Math.min(maxX, originX + SIZE - 1);
            maxZ = Math.min(maxZ, originZ + SIZE - 1);
            if (minX > maxX || minZ > maxZ) continue;

            float speed = (float) Math.sqrt(body.velocityX() * body.velocityX() + body.velocityZ() * body.velocityZ());
            float moveX = speed > 0.05f ? (float) body.velocityX() / speed : 0f;
            float moveZ = speed > 0.05f ? (float) body.velocityZ() / speed : 0f;
            float moveWeight = Math.min(1f, speed * 0.25f);
            float footprint = body.radius() + 0.38f;

            for (int cz = minZ; cz <= maxZ; cz++) {
                for (int cx = minX; cx <= maxX; cx++) {
                    float rx = (float) ((cx + 0.5) * CELL - body.x());
                    float rz = (float) ((cz + 0.5) * CELL - body.z());
                    float r = (float) Math.sqrt(rx * rx + rz * rz);
                    if (r > reach) continue;

                    float ox = r > 1e-3f ? rx / r : moveX;
                    float oz = r > 1e-3f ? rz / r : moveZ;
                    float dirX = ox + moveX * 0.9f * moveWeight;
                    float dirZ = oz + moveZ * 0.9f * moveWeight;
                    float dl = (float) Math.sqrt(dirX * dirX + dirZ * dirZ);
                    if (dl < 1e-4f) continue;
                    dirX /= dl;
                    dirZ /= dl;

                    float strength = 1f - smooth(body.radius() * 0.3f, reach, r);
                    int i = index(cx, cz);
                    targetX[i] += dirX * strength * 1.05f;
                    targetZ[i] += dirZ * strength * 1.05f;
                    any = true;

                    if (body.grounded()) {
                        float rate = dt * (2.6f + speed * 3.2f);
                        if (r < footprint) {
                            flat[i] = Math.min(1f, flat[i] + (1f - r / footprint) * rate);
                        } else {
                            float rim = 1f - (r - footprint) / (reach - footprint);
                            if (flat[i] < 0.45f) flat[i] = Math.min(0.45f, flat[i] + rim * rate * 0.5f);
                        }
                        flatX[i] += (dirX - flatX[i]) * 0.35f;
                        flatZ[i] += (dirZ - flatZ[i]) * 0.35f;
                        float fl = (float) Math.sqrt(flatX[i] * flatX[i] + flatZ[i] * flatZ[i]);
                        if (fl > 1e-4f) {
                            flatX[i] /= fl;
                            flatZ[i] /= fl;
                        }
                    }
                }
            }
        }
        if (any) active = true;
        return any;
    }

    private void integrate(float dt) {
        int steps = Math.max(1, (int) Math.ceil(dt / (1f / 120f)));
        float h = dt / steps;
        boolean stillActive = false;

        for (int i = 0; i < SIZE * SIZE; i++) {
            float tx = targetX[i], tz = targetZ[i];
            float tl = tx * tx + tz * tz;
            if (tl > 1.2f * 1.2f) {
                float s = 1.2f / (float) Math.sqrt(tl);
                tx *= s;
                tz *= s;
            }
            float bx = bendX[i], bz = bendZ[i], vx = velX[i], vz = velZ[i];
            if (bx == 0f && bz == 0f && vx == 0f && vz == 0f && tx == 0f && tz == 0f && flat[i] == 0f) continue;

            for (int s = 0; s < steps; s++) {
                vx += (STIFFNESS * (tx - bx) - DAMPING * vx) * h;
                vz += (STIFFNESS * (tz - bz) - DAMPING * vz) * h;
                bx += vx * h;
                bz += vz * h;
            }
            if (Math.abs(bx) + Math.abs(bz) + Math.abs(vx) + Math.abs(vz) < 2e-4f && tx == 0f && tz == 0f) {
                bx = bz = vx = vz = 0f;
            } else {
                stillActive = true;
            }
            bendX[i] = bx;
            bendZ[i] = bz;
            velX[i] = vx;
            velZ[i] = vz;

            if (flat[i] > 0f) {
                flat[i] = Math.max(0f, flat[i] - recoveryPerSecond * dt);
                stillActive = true;
            }
        }
        Arrays.fill(targetX, 0f);
        Arrays.fill(targetZ, 0f);
        active = stillActive;
    }

    private ByteBuffer encode() {
        ByteBuffer out = pixels;
        out.clear();
        for (int i = 0; i < SIZE * SIZE; i++) {
            float f = flat[i];
            float lie = f * f * (3f - 2f * f) * 1.55f;
            float ax = bendX[i] + flatX[i] * lie;
            float az = bendZ[i] + flatZ[i] * lie;
            out.put(encodeAngle(ax)).put(encodeAngle(az)).put((byte) Math.round(f * 255f)).put((byte) 255);
        }
        out.flip();
        return out;
    }

    private static byte encodeAngle(float a) {
        float n = Math.max(-1f, Math.min(1f, a / MAX_ANGLE));
        return (byte) Math.round(n * 127.5f + 127.5f);
    }

    private void scroll(int newX, int newZ) {
        if (originX == Integer.MIN_VALUE || Math.abs(newX - originX) >= SIZE || Math.abs(newZ - originZ) >= SIZE) {
            clearAll();
        } else {
            for (int x = Math.min(originX, newX); x < Math.max(originX, newX); x++) {
                clearColumn(x);
            }
            for (int z = Math.min(originZ, newZ); z < Math.max(originZ, newZ); z++) {
                clearRow(z);
            }
        }
        originX = newX;
        originZ = newZ;
    }

    private void clearAll() {
        Arrays.fill(bendX, 0f);
        Arrays.fill(bendZ, 0f);
        Arrays.fill(velX, 0f);
        Arrays.fill(velZ, 0f);
        Arrays.fill(flat, 0f);
        Arrays.fill(flatX, 0f);
        Arrays.fill(flatZ, 0f);
        uploadedIdle = false;
    }

    private void clearColumn(int cx) {
        int slot = Math.floorMod(cx, SIZE);
        for (int z = 0; z < SIZE; z++) clearSlot(z * SIZE + slot);
    }

    private void clearRow(int cz) {
        int slot = Math.floorMod(cz, SIZE);
        for (int x = 0; x < SIZE; x++) clearSlot(slot * SIZE + x);
    }

    private void clearSlot(int i) {
        bendX[i] = bendZ[i] = velX[i] = velZ[i] = 0f;
        flat[i] = flatX[i] = flatZ[i] = 0f;
    }

    private static int index(int cx, int cz) {
        return Math.floorMod(cz, SIZE) * SIZE + Math.floorMod(cx, SIZE);
    }

    private static float smooth(float edge0, float edge1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - edge0) / (edge1 - edge0)));
        return t * t * (3f - 2f * t);
    }

    public void setTrailSeconds(float seconds) {
        recoveryPerSecond = 1f / Math.max(0.5f, seconds);
    }

    public void reset() {
        originX = Integer.MIN_VALUE;
        originZ = Integer.MIN_VALUE;
        active = false;
        uploadedIdle = false;
    }

    public void close() {
        if (pixels != null) {
            MemoryUtil.memFree(pixels);
            pixels = null;
        }
        reset();
    }
}
