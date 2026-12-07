package amberware.modules.impl.render.capes;

import java.util.LinkedHashMap;
import java.util.Map;

import static amberware.modules.impl.render.capes.CapeNoise.*;

public final class CapeDesigns {
    public interface Design {
        default void prepare(CapeFrame f) {}

        void shade(CapeFrame f, float u, float v, float[] o);
    }

    private static final float ASPECT = 1.6f;
    private static final float TAU = (float) (Math.PI * 2);

    public static final Map<String, Design> ALL = new LinkedHashMap<>();

    static {
        ALL.put("Classic", CapeDesigns::image);
        ALL.put("Aurora", CapeDesigns::aurora);
        ALL.put("Galaxy", CapeDesigns::galaxy);
        ALL.put("Flames", CapeDesigns::flames);
        ALL.put("Black Hole", CapeDesigns::blackHole);
        ALL.put("Storm", new Design() {
            @Override
            public void prepare(CapeFrame f) {
                prepareStorm(f);
            }

            @Override
            public void shade(CapeFrame f, float u, float v, float[] o) {
                storm(f, u, v, o);
            }
        });
        ALL.put("Matrix", CapeDesigns::matrix);
        ALL.put("Liquid", CapeDesigns::liquid);
        ALL.put("Plasma", CapeDesigns::plasma);
        ALL.put("Ocean", CapeDesigns::ocean);
        ALL.put("Lava Lamp", CapeDesigns::lavaLamp);
        ALL.put("Sakura", CapeDesigns::sakura);
        ALL.put("Circuit", CapeDesigns::circuit);
        ALL.put("Hexagons", CapeDesigns::hexagons);
        ALL.put("Synthwave", CapeDesigns::synthwave);
        ALL.put("Warp", CapeDesigns::warp);
        ALL.put("Sonar", CapeDesigns::sonar);
        ALL.put("Pixels", CapeDesigns::pixels);
        ALL.put("Gradient", CapeDesigns::gradient);
        ALL.put("Chroma", CapeDesigns::chroma);
        ALL.put("Custom Image", CapeDesigns::image);
    }

    public static String[] names() {
        return ALL.keySet().toArray(new String[0]);
    }

    private CapeDesigns() {}

    private static float sin(float x) {
        return (float) Math.sin(x);
    }

    private static float cos(float x) {
        return (float) Math.cos(x);
    }

    private static float exp(float x) {
        return (float) Math.exp(x);
    }

    private static float sqrt(float x) {
        return (float) Math.sqrt(x);
    }

    private static float pow(float x, float p) {
        return (float) Math.pow(x, p);
    }

    private static float atan2(float y, float x) {
        return (float) Math.atan2(y, x);
    }

    private static float sq(float x) {
        return x * x;
    }

    private static float mod(float x, float m) {
        return x - m * fastFloor(x / m);
    }

    private static void set(float[] o, float[] c, float k) {
        o[0] = c[0] * k;
        o[1] = c[1] * k;
        o[2] = c[2] * k;
    }

    private static void add(float[] o, float[] c, float k) {
        o[0] += c[0] * k;
        o[1] += c[1] * k;
        o[2] += c[2] * k;
    }

    private static void scale(float[] o, float k) {
        o[0] *= k;
        o[1] *= k;
        o[2] *= k;
    }

    static void hsv(float h, float s, float v, float[] o) {
        h = fract(h) * 6f;
        int i = (int) h;
        float fr = h - i, p = v * (1 - s), q = v * (1 - s * fr), t = v * (1 - s * (1 - fr));
        switch (i) {
            case 0 -> { o[0] = v; o[1] = t; o[2] = p; }
            case 1 -> { o[0] = q; o[1] = v; o[2] = p; }
            case 2 -> { o[0] = p; o[1] = v; o[2] = t; }
            case 3 -> { o[0] = p; o[1] = q; o[2] = v; }
            case 4 -> { o[0] = t; o[1] = p; o[2] = v; }
            default -> { o[0] = v; o[1] = p; o[2] = q; }
        }
    }

    private static void stars(CapeFrame f, float u, float v, float cols, float density, float bright, float[] o, float[] color) {
        float gx = u * cols, gy = v * ASPECT * cols;
        int cx = fastFloor(gx), cy = fastFloor(gy);
        float h = hash(cx, cy, 11);
        if (h < 1f - density) return;
        float dx = fract(gx) - (0.2f + 0.6f * hash(cx, cy, 12));
        float dy = fract(gy) - (0.2f + 0.6f * hash(cx, cy, 13));
        float size = 0.004f + 0.012f * hash(cx, cy, 14);
        float twinkle = 0.55f + 0.45f * sin(f.t * (1.5f + h * 3f) + h * 60f);
        float i = Math.max(0f, 1f - (dx * dx + dy * dy) / size) * twinkle;
        if (h > 1f - density * 0.18f) {
            float ax = Math.abs(dx), ay = Math.abs(dy);
            i += (exp(-ax * 45f) * exp(-ay * 7f) + exp(-ay * 45f) * exp(-ax * 7f)) * 0.45f * twinkle;
        }
        add(o, color, i * bright);
    }

    private static void image(CapeFrame f, float u, float v, float[] o) {
        int[] img = f.image;
        if (img == null) {
            set(o, f.pal.bg, 1f);
            return;
        }
        int x = Math.min(f.imageWidth - 1, (int) (u * f.imageWidth));
        int y = Math.min(f.imageHeight - 1, (int) (v * f.imageHeight));
        int c = img[y * f.imageWidth + x];
        float a = ((c >>> 24) & 0xFF) / 255f;
        o[0] = ((c >> 16) & 0xFF) / 255f * a + f.pal.bg[0] * (1 - a);
        o[1] = ((c >> 8) & 0xFF) / 255f * a + f.pal.bg[1] * (1 - a);
        o[2] = (c & 0xFF) / 255f * a + f.pal.bg[2] * (1 - a);
    }

    private static void gradient(CapeFrame f, float u, float v, float[] o) {
        float ang = f.t * 0.25f;
        float s = ((u - 0.5f) * cos(ang) + (v - 0.5f) * ASPECT * sin(ang)) * 0.75f * f.scale + f.t * 0.12f;
        s += (noise(u * 3f, v * 5f, f.t * 0.2f) - 0.5f) * 0.18f;
        f.pal.cycle(s, o);
        scale(o, 0.82f + 0.18f * (1f - v));
    }

    private static void aurora(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        CapePalette.mix(p.bg, p.b, v * 0.3f, o);
        scale(o, 0.7f);
        stars(f, u, v, 22f, 0.09f, 0.9f, o, p.c);
        float[] col = f.tmp;
        for (int k = 0; k < 3; k++) {
            float n = fbm(u * f.scale * 2.2f + k * 1.7f, k * 3.1f, f.t * 0.12f + k, 3);
            float center = 0.3f + k * 0.12f + (n - 0.5f) * 0.5f + 0.1f * sin(u * 5f + f.t * 0.4f + k * 2f);
            float d = v - center;
            float curtain = d > 0 ? exp(-d * d * 70f) : exp(-d * d * 7f);
            float rays = 0.5f + 0.5f * noise(u * f.scale * 26f + n * 6f, f.t * 0.6f + k * 5f);
            CapePalette.mix(p.a, k == 1 ? p.b : p.c, 0.35f + 0.3f * (1 - curtain), col);
            add(o, col, curtain * rays * rays * (1.1f - k * 0.2f));
        }
    }

    private static void galaxy(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float x = (u - 0.5f) * 2f * f.scale, y = (v - 0.5f) * ASPECT * 2f * f.scale;
        float r = sqrt(x * x + y * y);
        float sw = atan2(y, x) - r * 2.2f + f.t * 0.12f;
        float sx = cos(sw) * r, sy = sin(sw) * r;
        float n1 = fbm(sx * 1.3f + 3f, sy * 1.3f, f.t * 0.04f, 4);
        float n2 = fbm(sx * 2.6f - 7f, sy * 2.6f + 2f, f.t * 0.06f + 5f, 3);
        set(o, p.bg, 1f);
        add(o, p.a, pow(n1, 3f) * 2.6f);
        CapePalette.mix(p.b, p.c, n2, f.tmp);
        add(o, f.tmp, pow(n2, 3.5f) * 2.2f);
        add(o, p.c, exp(-r * r * 3f) * 0.3f);
        stars(f, u, v, 26f, 0.12f, 1f, o, p.c);
    }

    private static void flames(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float x = u * f.scale * 3f, y = v * f.scale * 3f * ASPECT;
        float n = fbm(x * 1.2f, y + f.t * 2.4f, f.t * 0.5f, 4);
        float n2 = noise(x * 2.5f, y * 2f + f.t * 3.6f, f.t);
        float heat = v * 1.25f - 0.25f + (n - 0.5f) * 1.3f + (n2 - 0.5f) * 0.35f;
        if (heat <= 0) {
            set(o, p.bg, 1f);
        } else if (heat < 0.35f) {
            CapePalette.mix(p.bg, p.b, heat / 0.35f, o);
        } else if (heat < 0.7f) {
            CapePalette.mix(p.b, p.a, (heat - 0.35f) / 0.35f, o);
        } else if (heat < 1f) {
            CapePalette.mix(p.a, p.c, (heat - 0.7f) / 0.3f, o);
        } else {
            float w = clamp01((heat - 1f) * 2f);
            o[0] = lerp(p.c[0], 1f, w);
            o[1] = lerp(p.c[1], 1f, w);
            o[2] = lerp(p.c[2], 1f, w);
        }
        float ex = u * 18f, ey = v * 18f * ASPECT + f.t * 4f;
        int cx = fastFloor(ex), cy = fastFloor(ey);
        if (hash(cx, cy, 31) > 0.93f) {
            float dx = fract(ex) - 0.5f, dy = fract(ey) - 0.5f;
            add(o, p.c, Math.max(0, 1 - (dx * dx + dy * dy) * 30f) * (1 - v * 0.3f));
        }
    }

    private static void blackHole(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float x = (u - 0.5f) / f.scale, y = (v - 0.45f) * ASPECT / f.scale;
        float r = sqrt(x * x + y * y) + 1e-4f;
        float bend = 0.018f / (r + 0.04f);
        set(o, p.bg, 0.6f);
        stars(f, u + x / r * bend, v + y / r * bend, 24f, 0.14f, 1f, o, p.c);
        float swirl = atan2(y, x) + 2.2f / (r + 0.15f) - f.t * 1.4f;
        float disk = exp(-sq((r - 0.27f) / 0.11f));
        float streak = 0.5f + 0.5f * sin(swirl * 5f + fbm(r * 10f, swirl, f.t * 0.2f, 2) * 4f);
        CapePalette.mix(p.b, p.a, streak, f.tmp);
        add(o, f.tmp, disk * (0.5f + 0.7f * streak));
        add(o, p.c, disk * disk * streak * 0.6f + exp(-sq((r - 0.155f) / 0.012f)) * 1.3f);
        scale(o, smooth(0.13f, 0.15f, r));
    }

    private static void prepareStorm(CapeFrame f) {
        float period = 2.3f;
        int cycle = fastFloor(f.t / period);
        float phase = f.t - cycle * period;
        f.boltI = 0;
        f.boltN = 0;
        if (hash(cycle, 3) < 0.3f || phase > 0.45f) return;
        float flicker = (phase < 0.08f || (phase > 0.16f && phase < 0.24f)) ? 1f : 0.35f;
        f.boltI = (1f - phase / 0.45f) * flicker;
        float x = 0.2f + 0.6f * hash(cycle, 1);
        float end = 0.65f + 0.35f * hash(cycle, 2);
        int n = f.boltX.length;
        for (int i = 0; i < n; i++) {
            f.boltX[i] = x;
            f.boltY[i] = end * i / (n - 1);
            x += (hash(cycle, 10 + i) - 0.5f) * 0.14f;
            x = Math.max(0.05f, Math.min(0.95f, x));
        }
        f.boltN = n;
    }

    private static void storm(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float clouds = fbm(u * 3f * f.scale, v * 3f * ASPECT * f.scale - f.t * 0.15f, f.t * 0.1f, 4);
        CapePalette.mix(p.bg, p.b, clamp01(clouds * 1.25f - 0.1f), o);
        add(o, p.a, pow(clouds, 3f) * 0.35f);
        if (noise(u * 70f, v * 5f * ASPECT - f.t * 16f) > 0.86f) add(o, p.c, 0.12f);
        if (f.boltI <= 0) return;
        float best = 9f;
        for (int i = 0; i < f.boltN - 1; i++) {
            float ax = f.boltX[i], ay = f.boltY[i] * ASPECT;
            float dx = f.boltX[i + 1] - ax, dy = f.boltY[i + 1] * ASPECT - ay;
            float px = u - ax, py = v * ASPECT - ay;
            float h = clamp01((px * dx + py * dy) / (dx * dx + dy * dy));
            float ex = px - dx * h, ey = py - dy * h;
            best = Math.min(best, ex * ex + ey * ey);
        }
        float d = sqrt(best);
        add(o, p.a, f.boltI * (exp(-d * 14f) * 0.4f + clouds * 0.25f));
        add(o, p.c, f.boltI * exp(-d * 120f) * 1.6f);
    }

    private static void matrix(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float cols = Math.max(6f, 13f * f.scale);
        float rows = cols * ASPECT * 1.25f;
        int ci = fastFloor(u * cols);
        float h = hash(ci, 77);
        float head = fract(f.t * (0.35f + h * 0.55f) * 0.45f + h * 7.3f) * 1.7f - 0.35f;
        float trail = 0.3f + hash(ci, 9) * 0.45f;
        float d = head - v;
        float rf = v * rows;
        int ri = fastFloor(rf);
        int glyph = ihash(ci, ri, fastFloor(f.t * 3f + h * 10f + (hash(ci, ri) > 0.8f ? f.t * 6f : 0)));
        int gx = fastFloor(fract(u * cols) * 5f) - 1;
        int gy = fastFloor(fract(rf) * 7f) - 1;
        boolean on = gx >= 0 && gx < 3 && gy >= 0 && gy < 5 && ((glyph >> (gx + gy * 3)) & 1) == 1;
        set(o, p.bg, 0.7f);
        if (!on) return;
        add(o, p.b, 0.07f);
        if (d >= 0 && d < trail) {
            float i = 1f - d / trail;
            if (d < 0.025f) add(o, p.c, 1.2f);
            else add(o, p.a, i * i * 1.2f);
        }
    }

    private static void liquid(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float px = u * 2.5f * f.scale, py = v * 4f * f.scale;
        float q1 = fbm(px, py, f.t * 0.1f, 3);
        float q2 = fbm(px + 5.2f, py + 1.3f, f.t * 0.1f, 3);
        float r = fbm(px + 3.5f * q1 + 1.7f, py + 3.5f * q2 + 9.2f, f.t * 0.15f, 4);
        p.ramp(r * 1.35f - 0.05f, o);
        add(o, p.c, pow(smooth(0.55f, 0.78f, r), 3f) * 0.9f);
    }

    private static void plasma(CapeFrame f, float u, float v, float[] o) {
        float s = 8f * f.scale, x = u * s, y = v * ASPECT * s, t = f.t;
        float v1 = sin(x + t);
        float v2 = sin((x * sin(t * 0.5f) + y * cos(t * 0.33f)) + t);
        float cx = x * 0.1f + 0.5f * sin(t * 0.2f), cy = y * 0.1f + 0.5f * cos(t * 0.33f);
        float v3 = sin(sqrt(100f * (cx * cx + cy * cy) + 1f) + t);
        float val = (v1 + v2 + v3) / 3f;
        f.pal.cycle(val * 0.5f + 0.5f + t * 0.05f, o);
        scale(o, 0.75f + 0.25f * (val * 0.5f + 0.5f));
    }

    private static void ocean(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float y = v * ASPECT;
        CapePalette.mix(p.b, p.bg, clamp01(v * 1.1f), o);
        float w = sin(y * 14f * f.scale + sin(u * 6f * f.scale + f.t * 1.3f) * 1.8f - f.t * 2f);
        float foam = smooth(0.9f, 1f, w) * (0.4f + 0.6f * noise(u * 20f, y * 20f, f.t));
        float cn = fbm(u * 4f * f.scale, y * 4f * f.scale, f.t * 0.35f, 2);
        float caustic = pow(1f - Math.abs(sin(cn * 14f)), 6f);
        add(o, p.a, caustic * 0.55f * (1f - v * 0.6f));
        add(o, p.c, foam * 0.7f * (1f - v * 0.5f));
    }

    private static void lavaLamp(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float x = u, y = v * ASPECT, field = 0;
        for (int k = 0; k < 7; k++) {
            float bx = 0.5f + 0.32f * sin(f.t * 0.23f * (1 + k * 0.13f) + k * 2.1f);
            float by = 0.8f + 0.75f * sin(f.t * 0.17f * (1 + k * 0.11f) + k * 1.3f);
            float r = (0.1f + 0.04f * hash(k)) * f.scale;
            float dx = x - bx, dy = y - by;
            field += r * r / (dx * dx + dy * dy + 1e-4f);
        }
        CapePalette.mix(p.bg, p.b, 0.2f + 0.25f * v, o);
        add(o, p.a, Math.min(field, 1f) * 0.25f);
        float inside = smooth(0.9f, 1.1f, field);
        if (inside > 0) {
            CapePalette.mix(p.a, p.c, clamp01((field - 1f) * 0.4f), f.tmp);
            CapePalette.mix(o, f.tmp, inside, o);
        }
    }

    private static void sakura(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        CapePalette.mix(p.bg, p.b, 0.25f + 0.45f * v, o);
        for (int layer = 0; layer < 2; layer++) {
            float density = (layer == 0 ? 3.2f : 5.5f) * f.scale;
            float size = layer == 0 ? 0.75f : 0.6f;
            float px = u * density + sin(f.t * 0.7f + v * 4f + layer) * 0.3f;
            float py = v * ASPECT * density - f.t * (0.8f - layer * 0.3f);
            int cx = fastFloor(px), cy = fastFloor(py);
            if (hash(cx, cy, layer + 40) < 0.4f) continue;
            float h = hash(cx, cy, layer + 50);
            float lx = fract(px) - 0.5f - (hash(cx, cy, layer + 60) - 0.5f) * 0.35f;
            float ly = fract(py) - 0.5f - (h - 0.5f) * 0.35f;
            float ang = f.t * (h - 0.5f) * 3f + h * TAU;
            float ca = cos(ang), sa = sin(ang);
            float rx = lx * ca - ly * sa, ry = lx * sa + ly * ca;
            float a = size * 0.5f, b = size * 0.3f;
            float d = sq(rx / a) + sq(ry / b);
            if (d > 1f || (rx > a * 0.7f && Math.abs(ry) < b * 0.3f)) continue;
            CapePalette.mix(p.a, p.c, 0.15f + 0.45f * (1f - d) + 0.2f * (rx / a), f.tmp);
            CapePalette.mix(o, f.tmp, smooth(1f, 0.75f, d) * (layer == 0 ? 1f : 0.8f), o);
        }
    }

    private static void circuit(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float cols = 8f * f.scale, rows = cols * ASPECT;
        float gx = u * cols, gy = v * rows;
        int ci = fastFloor(gx), ri = fastFloor(gy);
        float lx = fract(gx), ly = fract(gy);
        int h = ihash(ci, ri, 3);
        set(o, p.bg, 1f);
        add(o, p.b, 0.08f);
        float w = 0.07f;
        boolean lineH = (h & 1) != 0 && Math.abs(ly - 0.5f) < w;
        boolean lineV = (h & 2) != 0 && Math.abs(lx - 0.5f) < w;
        if (lineH || lineV) add(o, p.b, 0.55f);
        float pulse = 0;
        if (lineH) pulse = Math.max(pulse, exp(-fract(gx * 0.25f - f.t * 0.9f + hash(ri, 5)) * 22f));
        if (lineV) pulse = Math.max(pulse, exp(-fract(gy * 0.25f - f.t * 0.9f + hash(ci, 6)) * 22f));
        add(o, p.a, pulse * 1.3f);
        if ((h & 12) == 12) {
            float d = sqrt(sq(lx - 0.5f) + sq(ly - 0.5f));
            if (d < 0.22f) {
                float beat = 0.5f + 0.5f * sin(f.t * 3f + (h & 0xFF));
                if (d > 0.15f) add(o, p.c, 0.7f);
                else add(o, p.a, beat);
            }
        }
    }

    private static void hexagons(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float s = 0.11f / f.scale;
        float px = u / s, py = v * ASPECT / s;
        float ry = 1.7320508f;
        float ax = mod(px, 1f) - 0.5f, ay = mod(py, ry) - ry * 0.5f;
        float bx = mod(px - 0.5f, 1f) - 0.5f, by = mod(py - ry * 0.5f, ry) - ry * 0.5f;
        boolean useA = ax * ax + ay * ay < bx * bx + by * by;
        float gx = useA ? ax : bx, gy = useA ? ay : by;
        float idx = px - gx, idy = py - gy;
        float d = Math.max(Math.abs(gx) * 0.5f + Math.abs(gy) * 0.8660254f, Math.abs(gx));
        float edge = smooth(0.40f, 0.48f, d);
        float dist = sqrt(sq(idx - 0.5f / s) + sq(idy - 0.8f / s));
        float wave = 0.5f + 0.5f * sin(f.t * 2.2f - dist * 0.55f + hash(fastFloor(idx * 2), fastFloor(idy * 2)) * 2f);
        CapePalette.mix(p.bg, p.a, wave * wave * wave * 0.75f, o);
        add(o, wave > 0.8f ? p.c : p.b, edge * (0.45f + 0.55f * wave));
    }

    private static void synthwave(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float horizon = 0.58f;
        if (v < horizon) {
            float t = v / horizon;
            CapePalette.mix(p.bg, p.a, t * t * 0.9f, o);
            stars(f, u, v, 20f, 0.08f, (1 - t) * 0.9f, o, p.c);
            float r = 0.27f, dx = u - 0.5f, dy = v * ASPECT - 0.40f * ASPECT;
            float d = sqrt(dx * dx + dy * dy);
            if (d < r) {
                float sy = (dy + r) / (2 * r);
                boolean cut = sy > 0.5f && fract(sy * 7f - f.t * 0.5f) < (sy - 0.5f) * 0.9f;
                if (!cut) CapePalette.mix(p.c, p.a, sy, o);
            } else {
                add(o, p.a, exp(-(d - r) * 14f) * 0.35f);
            }
        } else {
            float depth = v - horizon + 0.004f;
            float z = 0.18f / depth;
            float xw = (u - 0.5f) / depth * 0.22f;
            float lz = Math.abs(fract(z + f.t * 0.9f) - 0.5f);
            float lx = Math.abs(fract(xw * 2f) - 0.5f);
            float thick = 0.06f + depth * 0.5f;
            float lineZ = lz < thick * 0.35f ? 1f - lz / (thick * 0.35f) : 0;
            float lineX = lx < thick * 0.5f ? 1f - lx / (thick * 0.5f) : 0;
            set(o, p.bg, 0.9f);
            add(o, p.a, Math.max(0, 1 - depth * 2.2f) * 0.12f);
            add(o, p.b, Math.max(lineZ, lineX) * 1.1f);
        }
        add(o, p.a, exp(-Math.abs(v - horizon) * 45f) * 0.6f);
    }

    private static void warp(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float x = u - 0.5f, y = (v - 0.5f) * ASPECT;
        float r = sqrt(x * x + y * y);
        float ang = atan2(y, x) / TAU + 0.5f;
        set(o, p.bg, 1f);
        add(o, p.b, exp(-r * 6f) * 0.5f);
        for (int k = 0; k < 3; k++) {
            float sf = ang * (70f + k * 45f) * f.scale;
            int si = fastFloor(sf);
            float h = hash(si, k + 20);
            if (h < 0.35f) continue;
            float pos = fract(h * 13.7f + f.t * (0.25f + h * 0.6f) * 0.35f);
            float starR = pos * pos * 1.15f;
            float len = 0.02f + pos * 0.16f;
            float rd = r - starR;
            float across = Math.abs(sf - si - 0.5f);
            if (across < 0.2f && rd < 0 && rd > -len) {
                CapePalette.mix(p.a, p.c, pos, f.tmp);
                add(o, f.tmp, (1f + rd / len) * pos * (1f - across * 5f) * 1.6f);
            }
        }
    }

    private static void sonar(CapeFrame f, float u, float v, float[] o) {
        CapePalette p = f.pal;
        float x = u - 0.5f, y = (v - 0.45f) * ASPECT;
        float r = sqrt(x * x + y * y);
        set(o, p.bg, 1f);
        add(o, p.b, 0.12f);
        float rings = fract(r * 5f * f.scale - f.t * 0.7f);
        float pulse = smooth(0.82f, 1f, rings) + pow(rings, 6f) * 0.25f;
        float fade = clamp01(1f - r * 0.9f);
        add(o, p.a, pulse * fade);
        add(o, p.c, pulse * pulse * pulse * pulse * fade * 0.8f);
        float sweep = fract(atan2(y, x) / TAU - f.t * 0.25f);
        add(o, p.a, pow(sweep, 8f) * 0.45f * fade);
        if (Math.abs(x) < 0.004f || Math.abs(y) < 0.006f) add(o, p.b, 0.3f);
    }

    private static void pixels(CapeFrame f, float u, float v, float[] o) {
        float cells = 9f * f.scale;
        float gx = u * cells, gy = v * ASPECT * cells;
        int cx = fastFloor(gx), cy = fastFloor(gy);
        float n = noise(cx * 0.35f, cy * 0.35f + f.t * 0.6f, f.t * 0.25f);
        f.pal.cycle(n * 1.6f + f.t * 0.05f, o);
        float beat = 0.7f + 0.3f * sin(f.t * 4f + hash(cx, cy) * TAU);
        if (fract(gx) < 0.08f || fract(gy) < 0.08f) beat *= 0.35f;
        scale(o, beat);
    }

    private static void chroma(CapeFrame f, float u, float v, float[] o) {
        hsv((u * 0.5f + v * 0.8f) * f.scale - f.t * 0.3f, f.chromaSaturation, 1f, o);
        scale(o, 0.85f + 0.15f * sin((u - v) * 9f + f.t * 2f));
    }
}
