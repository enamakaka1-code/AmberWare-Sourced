package amberware.modules.impl.render.grassfield;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

public final class GrassFieldMesh {
    public static final int VERTEX_SIZE = 36;
    public static final int SECTOR_SIZE = 8;

    static final int MAT_GRASS = 255;
    static final int MAT_SEED = 220;
    static final int MAT_STEM = 200;
    static final int MAT_PETAL = 150;
    static final int MAT_LEAF = 120;
    static final int MAT_CENTER = 100;
    static final int MAT_GROUND = 50;
    static final int MAT_GROUND_SIDE = 30;

    private static final int BLADE_SEGMENTS = 4;
    private static final int SHORT_SEGMENTS = 2;
    private static final int PETALS = 8;
    private static final float MAX_SKIRT = 4f;

    public record Snapshot(int anchorX, int anchorY, int anchorZ, int halfSize, float[] surface, float[] terrain) {
        public float surfaceAt(int dx, int dz) {
            return at(surface, dx, dz);
        }

        public float terrainAt(int dx, int dz) {
            return at(terrain, dx, dz);
        }

        private float at(float[] data, int dx, int dz) {
            if (dx < -halfSize || dx > halfSize || dz < -halfSize || dz > halfSize) return Float.NaN;
            int size = halfSize * 2 + 1;
            return data[(dz + halfSize) * size + (dx + halfSize)];
        }
    }

    public record Settings(float density, float height, float flowers, float flowerSize,
                           boolean groundCover, int grassColor, String palette, float dryness) {
    }

    public record Sector(float minX, float minY, float minZ, float maxX, float maxY, float maxZ,
                         int firstIndex, int indexCount) {
    }

    public static final class Result {
        public final Snapshot snapshot;
        public final ByteBuffer vertices;
        public final ByteBuffer indices;
        public final int vertexCount;
        public final int indexCount;
        public final List<Sector> sectors;
        public final long generation;

        Result(Snapshot snapshot, ByteBuffer vertices, ByteBuffer indices, int vertexCount, int indexCount,
               List<Sector> sectors, long generation) {
            this.snapshot = snapshot;
            this.vertices = vertices;
            this.indices = indices;
            this.vertexCount = vertexCount;
            this.indexCount = indexCount;
            this.sectors = sectors;
            this.generation = generation;
        }

        public void free() {
            MemoryUtil.memFree(vertices);
            MemoryUtil.memFree(indices);
        }
    }

    private final Snapshot snapshot;
    private final Settings settings;
    private final long generation;

    private ByteBuffer vertices;
    private ByteBuffer indices;
    private int vertexCount;
    private int indexCount;

    private float secMinX, secMinY, secMinZ, secMaxX, secMaxY, secMaxZ;

    private final float[] grassBase = new float[3];
    private final float[] grassMid = new float[3];
    private final float[] grassTip = new float[3];
    private final float[][] petalPalette;
    private final float[] petalWeights;

    private final float[] tipOut = new float[6];

    public GrassFieldMesh(Snapshot snapshot, Settings settings, long generation) {
        this.snapshot = snapshot;
        this.settings = settings;
        this.generation = generation;

        float r = ((settings.grassColor() >> 16) & 0xFF) / 255f;
        float g = ((settings.grassColor() >> 8) & 0xFF) / 255f;
        float b = (settings.grassColor() & 0xFF) / 255f;
        set(grassBase, r * 0.40f, g * 0.46f, b * 0.42f);
        set(grassMid, r, g, b);
        set(grassTip, Math.min(1f, r * 1.75f + 0.05f), Math.min(1f, g * 1.32f + 0.03f), Math.min(1f, b * 1.5f));

        Palette p = Palette.of(settings.palette());
        this.petalPalette = p.colors;
        this.petalWeights = p.weights;
    }

    public Result build() {
        int half = snapshot.halfSize();
        int columns = (half * 2 + 1) * (half * 2 + 1);
        float d = settings.density();
        float perColumn = d * 1.25f * (BLADE_SEGMENTS * 2 + 1) + d * 0.8f * (SHORT_SEGMENTS * 2 + 1)
                + settings.flowers() * 1.7f * (BLADE_SEGMENTS * 2 + 1 + PETALS * 10 + 7) + 120;
        long estVerts = (long) (columns * 0.8f * perColumn) + 1024;
        long estIndices = estVerts * 2;
        vertices = MemoryUtil.memAlloc((int) Math.min(Integer.MAX_VALUE - 8, estVerts * VERTEX_SIZE));
        indices = MemoryUtil.memAlloc((int) Math.min(Integer.MAX_VALUE - 8, estIndices * 4));

        List<Sector> sectors = new ArrayList<>();
        float radiusSq = (half + 0.5f) * (half + 0.5f);

        for (int sz = -half; sz <= half; sz += SECTOR_SIZE) {
            for (int sx = -half; sx <= half; sx += SECTOR_SIZE) {
                int sectorStart = indexCount;
                secMinX = secMinY = secMinZ = Float.POSITIVE_INFINITY;
                secMaxX = secMaxY = secMaxZ = Float.NEGATIVE_INFINITY;

                for (int dz = sz; dz < Math.min(sz + SECTOR_SIZE, half + 1); dz++) {
                    for (int dx = sx; dx < Math.min(sx + SECTOR_SIZE, half + 1); dx++) {
                        if (dx * dx + dz * dz > radiusSq) continue;
                        float surface = snapshot.surfaceAt(dx, dz);
                        if (Float.isNaN(surface)) continue;
                        buildColumn(dx, dz, surface);
                    }
                }

                if (indexCount > sectorStart) {
                    sectors.add(new Sector(secMinX, secMinY, secMinZ, secMaxX, secMaxY, secMaxZ,
                            sectorStart, indexCount - sectorStart));
                }
            }
        }

        vertices.flip();
        indices.flip();
        return new Result(snapshot, vertices, indices, vertexCount, indexCount, sectors, generation);
    }

    private void buildColumn(int dx, int dz, float surface) {
        float y = surface - snapshot.anchorY();
        int wx = snapshot.anchorX() + dx;
        int wz = snapshot.anchorZ() + dz;
        Rng rng = new Rng(hash(wx, wz));

        float patch = fbm(wx * 0.07f, wz * 0.07f);
        float heightPatch = fbm(wx * 0.11f + 31.7f, wz * 0.11f - 12.3f);
        float flowerPatch = fbm(wx * 0.13f - 71.1f, wz * 0.13f + 45.9f);
        float cloverPatch = fbm(wx * 0.19f + 13.3f, wz * 0.19f + 91.7f);
        float seedPatch = fbm(wx * 0.09f - 44.4f, wz * 0.09f - 2.9f);

        if (settings.groundCover()) {
            ground(dx, dz, y, surface, wx, wz);
        }

        int clumps = 2 + (int) (rng.next() * 3f);
        float[] clumpX = new float[clumps];
        float[] clumpZ = new float[clumps];
        for (int c = 0; c < clumps; c++) {
            clumpX[c] = 0.15f + 0.7f * rng.next();
            clumpZ[c] = 0.15f + 0.7f * rng.next();
        }
        float bladeAmount = settings.density() * (0.78f + 0.44f * patch);
        for (int i = 0, n = count(rng, bladeAmount); i < n; i++) {
            if (rng.next() < 0.68f) {
                int c = (int) (rng.next() * clumps);
                float a = rng.next() * (float) (Math.PI * 2);
                float r = 0.03f + 0.2f * rng.next() * rng.next();
                float bx = Math.max(0.02f, Math.min(0.98f, clumpX[c] + (float) Math.cos(a) * r));
                float bz = Math.max(0.02f, Math.min(0.98f, clumpZ[c] + (float) Math.sin(a) * r));
                grassBlade(rng, dx + bx, y, dz + bz, patch, heightPatch, a + (rng.next() - 0.5f) * 0.9f, 0.12f);
            } else {
                grassBlade(rng, dx + rng.next(), y, dz + rng.next(), patch, heightPatch, Float.NaN, 0f);
            }
        }

        float shortAmount = settings.density() * 0.7f * (0.7f + 0.6f * (1f - patch));
        for (int i = 0, n = count(rng, shortAmount); i < n; i++) {
            shortBlade(rng, dx + rng.next(), y, dz + rng.next(), patch);
        }

        if (cloverPatch > 0.52f) {
            float cloverAmount = (cloverPatch - 0.52f) * 22f;
            for (int i = 0, n = count(rng, cloverAmount); i < n; i++) {
                clover(rng, dx + 0.05f + rng.next() * 0.9f, y, dz + 0.05f + rng.next() * 0.9f);
            }
        }

        float seedAmount = (settings.density() / 34f) * 0.55f * (0.2f + 1.6f * seedPatch * seedPatch);
        for (int i = 0, n = count(rng, seedAmount); i < n; i++) {
            seedGrass(rng, dx + rng.next(), y, dz + rng.next(), heightPatch);
        }

        if (settings.flowers() > 0f) {
            float flowerAmount = settings.flowers() * (0.2f + 1.5f * flowerPatch * flowerPatch);
            for (int i = 0, n = count(rng, flowerAmount); i < n; i++) {
                flower(rng, dx + 0.1f + rng.next() * 0.8f, y, dz + 0.1f + rng.next() * 0.8f, heightPatch);
            }
        }
    }

    private static int count(Rng rng, float amount) {
        int whole = (int) amount;
        return whole + (rng.next() < amount - whole ? 1 : 0);
    }

    private void ground(int dx, int dz, float y, float surface, int wx, int wz) {
        float top = y + 0.012f;
        float skirtTop = top + 0.005f;
        float rank = 0.45f + 0.45f * hash01(wx * 7 + 3, wz * 13 - 5);
        float rootX = dx + 0.5f;
        float rootZ = dz + 0.5f;

        int base = vertexCount;
        float grow = 0.02f;
        for (int corner = 0; corner < 4; corner++) {
            int ox = (corner == 1 || corner == 2) ? 1 : 0;
            int oz = (corner >= 2) ? 1 : 0;
            float[] c = groundColor(wx + ox, wz + oz);
            vertex(dx + ox + (ox == 0 ? -grow : grow), top, dz + oz + (oz == 0 ? -grow : grow),
                    c[0], c[1], c[2], MAT_GROUND, 0f, rank, rootX, rootZ, top, 0f, 0f, 1f, 0f);
        }
        quad(base, base + 1, base + 2, base + 3);

        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] dir : dirs) {
            float neighbour = snapshot.terrainAt(dx + dir[0], dz + dir[1]);
            float drop = Float.isNaN(neighbour) ? 0f : surface - neighbour;
            if (drop < 0.05f) continue;
            drop = Math.min(drop, MAX_SKIRT);

            float bottom = y - drop;
            float fx, fz0, fz1, fx0, fx1;
            int start = vertexCount;
            float[] cTop = groundColor(wx + dir[0], wz + dir[1]);
            float[] cBottom = {cTop[0] * 0.85f + 0.03f, cTop[1] * 0.78f + 0.02f, cTop[2] * 0.75f + 0.01f};
            if (dir[0] != 0) {
                fx = dir[0] > 0 ? dx + 1 + 0.022f : dx - 0.022f;
                fz0 = dz;
                fz1 = dz + 1;
                vertex(fx, skirtTop, fz0, cTop[0], cTop[1], cTop[2], MAT_GROUND_SIDE, 0f, rank, rootX, rootZ, top, 0f, dir[0], 0f, 0f);
                vertex(fx, skirtTop, fz1, cTop[0], cTop[1], cTop[2], MAT_GROUND_SIDE, 0f, rank, rootX, rootZ, top, 0f, dir[0], 0f, 0f);
                vertex(fx, bottom, fz1, cBottom[0], cBottom[1], cBottom[2], MAT_GROUND_SIDE, 0f, rank, rootX, rootZ, bottom, 0f, dir[0], 0f, 0f);
                vertex(fx, bottom, fz0, cBottom[0], cBottom[1], cBottom[2], MAT_GROUND_SIDE, 0f, rank, rootX, rootZ, bottom, 0f, dir[0], 0f, 0f);
            } else {
                float fz = dir[1] > 0 ? dz + 1 + 0.022f : dz - 0.022f;
                fx0 = dx;
                fx1 = dx + 1;
                vertex(fx0, skirtTop, fz, cTop[0], cTop[1], cTop[2], MAT_GROUND_SIDE, 0f, rank, rootX, rootZ, top, 0f, 0f, 0f, dir[1]);
                vertex(fx1, skirtTop, fz, cTop[0], cTop[1], cTop[2], MAT_GROUND_SIDE, 0f, rank, rootX, rootZ, top, 0f, 0f, 0f, dir[1]);
                vertex(fx1, bottom, fz, cBottom[0], cBottom[1], cBottom[2], MAT_GROUND_SIDE, 0f, rank, rootX, rootZ, bottom, 0f, 0f, 0f, dir[1]);
                vertex(fx0, bottom, fz, cBottom[0], cBottom[1], cBottom[2], MAT_GROUND_SIDE, 0f, rank, rootX, rootZ, bottom, 0f, 0f, 0f, dir[1]);
            }
            quad(start, start + 1, start + 2, start + 3);
            overhang(dx, dz, y, dir, wx, wz);
        }
    }

    private void overhang(int dx, int dz, float y, int[] dir, int wx, int wz) {
        Rng rng = new Rng(hash(wx * 31 + dir[0] * 7, wz * 17 + dir[1] * 13));
        float facing = (float) Math.atan2(dir[1], dir[0]);
        int count = 5 + (int) (rng.next() * 4);
        for (int i = 0; i < count; i++) {
            float along = rng.next();
            float inset = 0.04f + 0.12f * rng.next();
            float x = dir[0] != 0 ? (dir[0] > 0 ? dx + 1 - inset : dx + inset) : dx + along;
            float z = dir[1] != 0 ? (dir[1] > 0 ? dz + 1 - inset : dz + inset) : dz + along;
            float height = settings.height() * (0.35f + 0.4f * rng.next());
            float width = 0.028f + 0.02f * rng.next();
            float lean = 0.75f + 0.55f * rng.next();
            float face = facing + (rng.next() - 0.5f) * 1.1f;
            float brightness = 0.8f + 0.3f * rng.next();
            float[] b = new float[3], m = new float[3], t = new float[3];
            tint(grassBase, brightness, 0f, b);
            tint(grassMid, brightness, 0f, m);
            tint(grassTip, brightness, 0.05f, t);
            blade(x, y, z, height, width, lean, face, (rng.next() - 0.5f) * 0.8f, rng.next() * 0.6f, MAT_GRASS,
                    SHORT_SEGMENTS + 1, b, m, t, x, z);
        }
    }

    private float[] groundColor(int x, int z) {
        float n = fbm(x * 0.21f + 5.3f, z * 0.21f - 8.1f);
        float shade = 0.7f + 0.5f * n;
        return new float[]{
                (grassBase[0] * 0.55f + grassMid[0] * 0.45f) * shade + 0.02f,
                (grassBase[1] * 0.55f + grassMid[1] * 0.45f) * shade + 0.01f,
                (grassBase[2] * 0.55f + grassMid[2] * 0.45f) * shade * 0.8f};
    }

    private void grassBlade(Rng rng, float x, float y, float z, float patch, float heightPatch,
                            float facingOverride, float extraLean) {
        float height = settings.height() * (0.5f + 0.62f * rng.next()) * (0.72f + 0.56f * heightPatch);
        float widthRoll = rng.next();
        float width = (widthRoll < 0.12f ? 0.055f + 0.02f * rng.next() : 0.026f + 0.024f * rng.next())
                * (0.75f + 0.3f * settings.height());
        float lean = 0.1f + 0.42f * (float) Math.pow(rng.next(), 1.4) + extraLean;
        float facing = Float.isNaN(facingOverride) ? rng.next() * (float) (Math.PI * 2) : facingOverride;
        float twist = (rng.next() - 0.5f) * 1.1f;
        float rank = rng.next();

        float brightness = 0.82f + 0.32f * rng.next() + (patch - 0.5f) * 0.2f;
        float warm = (rng.next() - 0.5f) * 0.14f + (patch - 0.5f) * 0.18f;
        float dryRoll = rng.next();

        float[] base = new float[3], mid = new float[3], tip = new float[3];
        tint(grassBase, brightness, warm, base);
        tint(grassMid, brightness, warm, mid);
        tint(grassTip, brightness, warm, tip);
        float dead = settings.dryness() * 0.6f + 0.02f;
        if (dryRoll < dead) {
            mix(base, 0.42f, 0.36f, 0.18f, 0.4f);
            mix(mid, 0.66f, 0.60f, 0.33f, 0.65f);
            mix(tip, 0.80f, 0.73f, 0.47f, 0.8f);
            lean = 0.7f + 0.5f * rng.next();
        } else if (dryRoll < dead + 0.08f + settings.dryness() * 0.5f) {
            mix(tip, 0.78f, 0.72f, 0.40f, 0.5f);
        }

        blade(x, y, z, height, width, lean, facing, twist, rank, MAT_GRASS, BLADE_SEGMENTS, base, mid, tip, x, z);
    }

    private void shortBlade(Rng rng, float x, float y, float z, float patch) {
        float height = (0.1f + 0.22f * rng.next()) * (0.6f + 0.5f * settings.height());
        float width = 0.022f + 0.016f * rng.next();
        float lean = 0.15f + 0.45f * rng.next();
        float facing = rng.next() * (float) (Math.PI * 2);
        float rank = 0.3f + 0.7f * rng.next();
        float brightness = 0.7f + 0.3f * rng.next();
        float warm = (rng.next() - 0.3f) * 0.2f + (patch - 0.5f) * 0.15f;

        float[] base = new float[3], mid = new float[3], tip = new float[3];
        tint(grassBase, brightness * 0.9f, warm, base);
        tint(grassMid, brightness * 0.85f, warm, mid);
        tint(grassTip, brightness * 0.8f, warm, tip);
        blade(x, y, z, height, width, lean, facing, 0f, rank, MAT_GRASS, SHORT_SEGMENTS, base, mid, tip, x, z);
    }

    private void seedGrass(Rng rng, float x, float y, float z, float heightPatch) {
        float height = settings.height() * (1.1f + 0.5f * rng.next()) * (0.85f + 0.3f * heightPatch);
        float lean = 0.06f + 0.2f * rng.next();
        float facing = rng.next() * (float) (Math.PI * 2);
        float rank = rng.next() * 0.5f;

        float[] base = {0.16f, 0.27f, 0.07f};
        float[] mid = {0.36f, 0.46f, 0.16f};
        float[] tip = {0.55f, 0.55f, 0.28f};
        blade(x, y, z, height, 0.012f, lean, facing, 0f, rank, MAT_STEM, BLADE_SEGMENTS, base, mid, tip, x, z);
        float tx = tipOut[0], ty = tipOut[1], tz = tipOut[2];
        float dx = tipOut[3], dy = tipOut[4], dz = tipOut[5];

        float length = 0.1f + 0.1f * rng.next();
        float width = 0.026f + 0.012f * rng.next();
        float purple = rng.next() * 0.5f;
        float sx = -dz, sz = dx;
        float sl = (float) Math.sqrt(sx * sx + sz * sz);
        if (sl < 1e-4f) {
            sx = 1f;
            sz = 0f;
        } else {
            sx /= sl;
            sz /= sl;
        }
        float nx = -sz * dy, ny = sz * dx - sx * dz, nz = sx * dy;
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        nx /= nl;
        ny /= nl;
        nz /= nl;

        int start = vertexCount;
        int steps = 4;
        for (int s = 0; s <= steps; s++) {
            float t = (float) s / steps;
            float px = tx + dx * length * t;
            float py = ty + dy * length * t;
            float pz = tz + dz * length * t;
            float hw = width * 0.5f * (float) Math.sin(Math.PI * (0.15f + 0.85f * t)) * (1f - 0.4f * t);
            float cr = lerp(0.62f, 0.58f + purple * 0.1f, t);
            float cg = lerp(0.56f, 0.46f - purple * 0.12f, t);
            float cb = lerp(0.34f, 0.30f + purple * 0.2f, t);
            vertex(px - sx * hw, py, pz - sz * hw, cr, cg, cb, MAT_SEED, 1f, rank, x, z, y, -1f, nx, ny, nz);
            vertex(px + sx * hw, py, pz + sz * hw, cr, cg, cb, MAT_SEED, 1f, rank, x, z, y, 1f, nx, ny, nz);
        }
        for (int s = 0; s < steps; s++) {
            int a = start + s * 2;
            quad(a, a + 1, a + 3, a + 2);
        }
    }

    private void clover(Rng rng, float x, float y, float z) {
        float lift = 0.035f + 0.07f * rng.next();
        float size = 0.045f + 0.025f * rng.next();
        float angle0 = rng.next() * (float) (Math.PI * 2);
        float rank = 0.35f + 0.65f * rng.next();
        float shade = 0.85f + 0.25f * rng.next();
        float cy = y + lift;

        float[][] outline = {{0f, 0f}, {0.5f, -0.62f}, {0.95f, -0.42f}, {0.86f, 0f}, {0.95f, 0.42f}, {0.5f, 0.62f}};
        for (int l = 0; l < 3; l++) {
            float a = angle0 + l * (float) (Math.PI * 2 / 3) + (rng.next() - 0.5f) * 0.3f;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            float droop = 0.25f + 0.2f * rng.next();
            int start = vertexCount;
            for (float[] o : outline) {
                float u = o[0] * size, v = o[1] * size;
                float px = x + u * ca - v * sa;
                float pz = z + u * sa + v * ca;
                float py = cy + u * 0.35f - o[0] * o[0] * size * droop;
                float mark = (o[0] > 0.3f && o[0] < 0.7f) ? 1.25f : 1f;
                vertex(px, py, pz, 0.17f * shade * mark, 0.36f * shade * mark, 0.11f * shade * mark,
                        MAT_LEAF, 0.6f, rank, x, z, y, o[1] * 1.6f, 0f, 1f, 0f);
            }
            for (int k = 1; k < outline.length - 1; k++) {
                tri(start, start + k, start + k + 1);
            }
        }
    }

    private void flower(Rng rng, float x, float y, float z, float heightPatch) {
        float stemHeight = settings.height() * (0.78f + 0.5f * rng.next()) * (0.85f + 0.3f * heightPatch);
        float lean = 0.04f + 0.16f * rng.next();
        float facing = rng.next() * (float) (Math.PI * 2);
        float rank = rng.next() * 0.22f;

        float[] stemBase = {0.10f, 0.20f, 0.05f};
        float[] stemMid = {0.22f, 0.40f, 0.10f};
        float[] stemTip = {0.30f, 0.50f, 0.14f};
        blade(x, y, z, stemHeight, 0.016f, lean, facing, 0f, rank, MAT_STEM, BLADE_SEGMENTS,
                stemBase, stemMid, stemTip, x, z);

        float tilt = 0.3f + 0.75f * rng.next();
        float tiltDir = facing + (rng.next() - 0.5f) * 1.2f;
        float nx = (float) (Math.sin(tilt) * Math.cos(tiltDir));
        float ny = (float) Math.cos(tilt);
        float nz = (float) (Math.sin(tilt) * Math.sin(tiltDir));
        float ax = ny, ay = -nx, az = 0f;
        float al = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        if (al < 1e-4f) {
            ax = 1f;
            ay = 0f;
            az = 0f;
        } else {
            ax /= al;
            ay /= al;
        }
        float bx = ny * az - nz * ay;
        float by = nz * ax - nx * az;
        float bz = nx * ay - ny * ax;

        float radius = 0.11f * settings.flowerSize() * (0.78f + 0.44f * rng.next());
        float[] petal = pickPetal(rng.next());
        float[] petalBase = new float[3];
        float[] petalTip = new float[3];
        float vary = 0.9f + 0.18f * rng.next();
        for (int i = 0; i < 3; i++) {
            petalTip[i] = Math.min(1f, petal[i] * vary + 0.05f);
            petalBase[i] = petal[i] * vary * 0.78f;
        }
        boolean white = petal[0] > 0.9f && petal[1] > 0.85f && petal[2] > 0.82f;
        if (white) {
            petalBase[0] = 0.95f;
            petalBase[1] = 0.80f;
            petalBase[2] = 0.78f;
        }

        float hx = tipOut[0] + nx * 0.01f;
        float hy = tipOut[1] + ny * 0.01f;
        float hz = tipOut[2] + nz * 0.01f;
        float angleOffset = rng.next() * (float) (Math.PI * 2);
        float petalHalfWidth = radius * 0.42f;

        float[][] outline = {
                {0.14f, 0f},
                {0.40f, -0.64f},
                {0.76f, -0.98f},
                {1.0f, -0.78f},
                {0.93f, -0.42f},
                {1.0f, 0f},
                {0.93f, 0.42f},
                {1.0f, 0.78f},
                {0.76f, 0.98f},
                {0.40f, 0.64f},
        };

        for (int p = 0; p < PETALS; p++) {
            float ang = angleOffset + p * (float) (Math.PI * 2 / PETALS) + (rng.next() - 0.5f) * 0.18f;
            float ca = (float) Math.cos(ang);
            float sa = (float) Math.sin(ang);
            float len = radius * (0.88f + 0.24f * rng.next());
            float cup = 0.16f + 0.18f * rng.next();
            float rdx = ax * ca + bx * sa;
            float rdy = ay * ca + by * sa;
            float rdz = az * ca + bz * sa;
            int start = vertexCount;
            for (float[] o : outline) {
                float u = o[0] * len;
                float v = o[1] * petalHalfWidth;
                float lu = u / radius;
                float lift = cup * radius * lu * lu;
                float px = u * ca - v * sa;
                float pz = u * sa + v * ca;
                float vx = hx + ax * px + bx * pz + nx * lift;
                float vy = hy + ay * px + by * pz + ny * lift;
                float vz = hz + az * px + bz * pz + nz * lift;
                float t = Math.min(1f, o[0]);
                float cr = lerp(petalBase[0], petalTip[0], t);
                float cg = lerp(petalBase[1], petalTip[1], t);
                float cb = lerp(petalBase[2], petalTip[2], t);
                float slope = 2f * cup * lu;
                float pnx = nx - rdx * slope;
                float pny = ny - rdy * slope;
                float pnz = nz - rdz * slope;
                float pl = (float) Math.sqrt(pnx * pnx + pny * pny + pnz * pnz);
                vertex(vx, vy, vz, cr, cg, cb, MAT_PETAL, 1f, rank, x, z, y, o[1], pnx / pl, pny / pl, pnz / pl);
            }
            for (int k = 1; k < outline.length - 1; k++) {
                tri(start, start + k, start + k + 1);
            }
        }

        float discRadius = radius * 0.22f;
        int centre = vertexCount;
        vertex(hx + nx * radius * 0.07f, hy + ny * radius * 0.07f, hz + nz * radius * 0.07f,
                0.80f, 0.52f, 0.08f, MAT_CENTER, 1f, rank, x, z, y, 0f, nx, ny, nz);
        for (int i = 0; i < 6; i++) {
            float ang = i * (float) (Math.PI * 2 / 6);
            float px = (float) Math.cos(ang) * discRadius;
            float pz = (float) Math.sin(ang) * discRadius;
            vertex(hx + ax * px + bx * pz + nx * radius * 0.03f,
                    hy + ay * px + by * pz + ny * radius * 0.03f,
                    hz + az * px + bz * pz + nz * radius * 0.03f,
                    0.96f, 0.78f, 0.16f, MAT_CENTER, 1f, rank, x, z, y, 1f, nx, ny, nz);
        }
        for (int i = 0; i < 6; i++) {
            tri(centre, centre + 1 + i, centre + 1 + (i + 1) % 6);
        }
    }

    private void blade(float x, float y, float z, float height, float width, float lean, float facing,
                       float twist, float rank, int material, int segments, float[] base, float[] mid, float[] tip,
                       float rootX, float rootZ) {
        float lx = (float) Math.cos(facing);
        float lz = (float) Math.sin(facing);
        int start = vertexCount;

        for (int s = 0; s <= segments; s++) {
            float t = (float) s / segments;
            float droop = Math.max(0f, lean - 0.35f) * 0.5f;
            float up = height * t * (1f - 0.2f * lean * t) - height * droop * t * t * t;
            float out = height * lean * t * t;
            float cx = x + lx * out;
            float cy = y + up;
            float cz = z + lz * out;

            float tx = lx * height * lean * 2f * t;
            float ty = height * (1f - 0.4f * lean * t) - 3f * height * droop * t * t;
            float tz = lz * height * lean * 2f * t;
            float sideAngle = facing + (float) (Math.PI / 2) + twist * t;
            float sx = (float) Math.cos(sideAngle);
            float sz = (float) Math.sin(sideAngle);
            float nx = -sz * ty;
            float ny = sz * tx - sx * tz;
            float nz = sx * ty;
            float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nl > 1e-6f) {
                nx /= nl;
                ny /= nl;
                nz /= nl;
            }

            float cr, cg, cb;
            if (t < 0.45f) {
                float k = smooth(t / 0.45f);
                cr = lerp(base[0], mid[0], k);
                cg = lerp(base[1], mid[1], k);
                cb = lerp(base[2], mid[2], k);
            } else {
                float k = smooth((t - 0.45f) / 0.55f);
                cr = lerp(mid[0], tip[0], k);
                cg = lerp(mid[1], tip[1], k);
                cb = lerp(mid[2], tip[2], k);
            }

            if (s == segments) {
                vertex(cx, cy, cz, cr, cg, cb, material, t, rank, rootX, rootZ, y, 0f, nx, ny, nz);
                float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
                tipOut[0] = cx;
                tipOut[1] = cy;
                tipOut[2] = cz;
                tipOut[3] = tx / tl;
                tipOut[4] = ty / tl;
                tipOut[5] = tz / tl;
            } else {
                float hw = width * 0.5f * (0.7f + 0.3f * smooth(t / 0.2f)) * (float) Math.pow(1f - t, 0.55);
                float lnx = nx - sx * 0.45f, lny = ny, lnz = nz - sz * 0.45f;
                float rnx = nx + sx * 0.45f, rny = ny, rnz = nz + sz * 0.45f;
                float ll = (float) Math.sqrt(lnx * lnx + lny * lny + lnz * lnz);
                float rl = (float) Math.sqrt(rnx * rnx + rny * rny + rnz * rnz);
                vertex(cx - sx * hw, cy, cz - sz * hw, cr, cg, cb, material, t, rank, rootX, rootZ, y, -1f,
                        lnx / ll, lny / ll, lnz / ll);
                vertex(cx + sx * hw, cy, cz + sz * hw, cr, cg, cb, material, t, rank, rootX, rootZ, y, 1f,
                        rnx / rl, rny / rl, rnz / rl);
            }
        }

        for (int s = 0; s < segments - 1; s++) {
            int a = start + s * 2;
            quad(a, a + 1, a + 3, a + 2);
        }
        int last = start + (segments - 1) * 2;
        tri(last, last + 1, last + 2);
    }

    private void vertex(float x, float y, float z, float r, float g, float b, int material,
                        float bend, float rank, float rootX, float rootZ, float rootY, float across,
                        float nx, float ny, float nz) {
        ensureVertexCapacity();
        ByteBuffer v = vertices;
        v.putFloat(x).putFloat(y).putFloat(z);
        v.put(toByte(r)).put(toByte(g)).put(toByte(b)).put((byte) material);
        v.putFloat(bend).putFloat(rank);
        v.putShort((short) Math.round(rootX * 256f)).putShort((short) Math.round(rootZ * 256f));
        v.putShort((short) Math.max(-32767, Math.min(32767, Math.round((y - rootY) * 1024f))))
                .putShort((short) Math.round(across * 1024f));
        v.put((byte) Math.round(nx * 127f)).put((byte) Math.round(ny * 127f)).put((byte) Math.round(nz * 127f)).put((byte) 0);
        vertexCount++;

        if (x < secMinX) secMinX = x;
        if (y < secMinY) secMinY = y;
        if (z < secMinZ) secMinZ = z;
        if (x > secMaxX) secMaxX = x;
        if (y > secMaxY) secMaxY = y;
        if (z > secMaxZ) secMaxZ = z;
    }

    private void tri(int a, int b, int c) {
        ensureIndexCapacity(3);
        indices.putInt(a).putInt(b).putInt(c);
        indexCount += 3;
    }

    private void quad(int a, int b, int c, int d) {
        tri(a, b, c);
        tri(a, c, d);
    }

    private void ensureVertexCapacity() {
        if (vertices.remaining() < VERTEX_SIZE) {
            vertices = MemoryUtil.memRealloc(vertices, grow(vertices.capacity()));
        }
    }

    private void ensureIndexCapacity(int count) {
        if (indices.remaining() < count * 4) {
            indices = MemoryUtil.memRealloc(indices, grow(indices.capacity()));
        }
    }

    private static int grow(int capacity) {
        long next = (long) capacity * 3 / 2 + 4096;
        if (next > Integer.MAX_VALUE - 8) throw new IllegalStateException("Grass field mesh too large");
        return (int) next;
    }

    private static byte toByte(float c) {
        return (byte) Math.max(0, Math.min(255, Math.round(c * 255f)));
    }

    private float[] pickPetal(float roll) {
        float total = 0f;
        for (float w : petalWeights) total += w;
        float acc = 0f;
        for (int i = 0; i < petalPalette.length; i++) {
            acc += petalWeights[i] / total;
            if (roll <= acc) return petalPalette[i];
        }
        return petalPalette[petalPalette.length - 1];
    }

    private static void tint(float[] src, float brightness, float warm, float[] out) {
        out[0] = clamp01(src[0] * brightness * (1f + warm * 1.6f));
        out[1] = clamp01(src[1] * brightness * (1f + warm * 0.25f));
        out[2] = clamp01(src[2] * brightness * (1f - warm));
    }

    private static void mix(float[] c, float r, float g, float b, float k) {
        c[0] = lerp(c[0], r, k);
        c[1] = lerp(c[1], g, k);
        c[2] = lerp(c[2], b, k);
    }

    private static void set(float[] c, float r, float g, float b) {
        c[0] = r;
        c[1] = g;
        c[2] = b;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float smooth(float t) {
        t = clamp01(t);
        return t * t * (3f - 2f * t);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(1f, v);
    }

    private static long hash(int x, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ 0x5DEECE66DL;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    private static float hash01(int x, int z) {
        return (hash(x, z) >>> 40) / (float) (1L << 24);
    }

    private static float valueNoise(float x, float z) {
        int ix = (int) Math.floor(x);
        int iz = (int) Math.floor(z);
        float fx = x - ix;
        float fz = z - iz;
        float ux = fx * fx * (3f - 2f * fx);
        float uz = fz * fz * (3f - 2f * fz);
        float a = hash01(ix, iz);
        float b = hash01(ix + 1, iz);
        float c = hash01(ix, iz + 1);
        float d = hash01(ix + 1, iz + 1);
        return lerp(lerp(a, b, ux), lerp(c, d, ux), uz);
    }

    private static float fbm(float x, float z) {
        return valueNoise(x, z) * 0.6f + valueNoise(x * 2.1f + 19.3f, z * 2.1f - 7.7f) * 0.4f;
    }

    private static final class Rng {
        private long state;

        Rng(long seed) {
            state = seed == 0 ? 0x2545F4914F6CDD1DL : seed;
        }

        float next() {
            state ^= state << 13;
            state ^= state >>> 7;
            state ^= state << 17;
            return (state >>> 40) / (float) (1L << 24);
        }
    }

    private record Palette(float[][] colors, float[] weights) {
        static Palette of(String name) {
            return switch (name) {
                case "Pastel" -> new Palette(new float[][]{
                        rgb(0xF7C6D9), rgb(0xFFFFFF), rgb(0xE6D3F5), rgb(0xFFE8B0), rgb(0xC9E4F7)
                }, new float[]{0.3f, 0.25f, 0.2f, 0.15f, 0.1f});
                case "Sunset" -> new Palette(new float[][]{
                        rgb(0xF2542D), rgb(0xF5A623), rgb(0xF7D046), rgb(0xD7263D), rgb(0xFFFFFF)
                }, new float[]{0.28f, 0.26f, 0.2f, 0.16f, 0.1f});
                case "Snow" -> new Palette(new float[][]{
                        rgb(0xFFFFFF), rgb(0xF4F1EA), rgb(0xF7E3EC)
                }, new float[]{0.6f, 0.25f, 0.15f});
                default -> new Palette(new float[][]{
                        rgb(0xF06AA4), rgb(0xFFFFFF), rgb(0xF7A8C8), rgb(0xD9307C), rgb(0xE5321E), rgb(0xF2C42E)
                }, new float[]{0.32f, 0.26f, 0.16f, 0.11f, 0.08f, 0.07f});
            };
        }

        private static float[] rgb(int c) {
            return new float[]{((c >> 16) & 0xFF) / 255f, ((c >> 8) & 0xFF) / 255f, (c & 0xFF) / 255f};
        }
    }
}
