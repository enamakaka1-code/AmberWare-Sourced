package amberware.modules.impl.render.capes;

final class CapeNoise {
    private CapeNoise() {}

    static float hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / 16777215f;
    }

    static float hash(int x, int y) {
        return hash(x, y, 0x5bd1e995);
    }

    static float hash(int x) {
        return hash(x, 0x27d4eb2d, 0x165667b1);
    }

    static int ihash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return h ^ (h >>> 16);
    }

    static float noise(float x, float y) {
        int ix = fastFloor(x), iy = fastFloor(y);
        float fx = x - ix, fy = y - iy;
        float sx = fx * fx * (3 - 2 * fx), sy = fy * fy * (3 - 2 * fy);
        float a = hash(ix, iy), b = hash(ix + 1, iy);
        float c = hash(ix, iy + 1), d = hash(ix + 1, iy + 1);
        return lerp(lerp(a, b, sx), lerp(c, d, sx), sy);
    }

    static float noise(float x, float y, float z) {
        int ix = fastFloor(x), iy = fastFloor(y), iz = fastFloor(z);
        float fx = x - ix, fy = y - iy, fz = z - iz;
        float sx = fx * fx * (3 - 2 * fx), sy = fy * fy * (3 - 2 * fy), sz = fz * fz * (3 - 2 * fz);
        float a = lerp(lerp(hash(ix, iy, iz), hash(ix + 1, iy, iz), sx),
                lerp(hash(ix, iy + 1, iz), hash(ix + 1, iy + 1, iz), sx), sy);
        float b = lerp(lerp(hash(ix, iy, iz + 1), hash(ix + 1, iy, iz + 1), sx),
                lerp(hash(ix, iy + 1, iz + 1), hash(ix + 1, iy + 1, iz + 1), sx), sy);
        return lerp(a, b, sz);
    }

    static float fbm(float x, float y, float z, int octaves) {
        float sum = 0, amp = 0.5f, norm = 0;
        for (int i = 0; i < octaves; i++) {
            sum += noise(x, y, z) * amp;
            norm += amp;
            x = x * 2.03f + 17.1f;
            y = y * 2.03f + 9.7f;
            z = z * 1.7f + 3.3f;
            amp *= 0.5f;
        }
        return sum / norm;
    }

    static int fastFloor(float v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }

    static float fract(float v) {
        return v - fastFloor(v);
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    static float clamp01(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    static float smooth(float e0, float e1, float x) {
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3 - 2 * t);
    }
}
