package amberware.modules.impl.render.capes;

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;

import static amberware.modules.impl.render.capes.CapeNoise.*;

public final class CapeArt {
    public record Config(
            String design, float speed, float patternScale, String shape,
            int[] palette, float hueShift, float hueCycle, float chromaSaturation,
            float brightness, float saturation,
            List<String> overlays,
            String borderStyle, float borderWidth, int borderColor, boolean borderPalette,
            String emblem, String emblemStyle, String emblemText, String emblemPosition,
            float emblemSize, boolean emblemVertical, int emblemColor, boolean emblemPalette,
            String lining, int liningColor,
            int width, int height, int fps,
            boolean elytra, Path imageFile
    ) {}

    public static final class Output {
        public final int width, height, textureWidth, textureHeight, elytraWidth, elytraHeight;
        public final int[] cape;
        public final int[] elytra;
        public boolean hasElytra;

        Output(int width, int height, int elytraWidth, int elytraHeight) {
            this.width = width;
            this.height = height;
            this.textureWidth = width / 10 * 64;
            this.textureHeight = width / 10 * 32;
            this.elytraWidth = elytraWidth;
            this.elytraHeight = elytraHeight;
            this.cape = new int[textureWidth * textureHeight];
            this.elytra = new int[elytraWidth * elytraHeight];
        }
    }

    private static final int ELYTRA_SCALE = 4;

    private final AtomicReference<Output> ready = new AtomicReference<>();
    private final ConcurrentLinkedQueue<Output> free = new ConcurrentLinkedQueue<>();
    private volatile Config config;
    private volatile boolean running;
    private Thread thread;

    private final CapeFrame frame = new CapeFrame();
    private final float[] o = new float[3];
    private float animTime;
    private long lastNanos;
    private int w, h;
    private float[] mask = new float[0];
    private float[] edge = new float[0];
    private float[] front = new float[0];
    private float[] emblemAlpha = new float[0];
    private float[] emblemLum = new float[0];
    private float[] emblemGlow = new float[0];
    private String shapeKey = "", emblemKey = "", imageKey = "";
    private final List<int[]> imageFrames = new ArrayList<>();
    private int[] imageDelays = new int[0];
    private int imageTotalMs;
    private BufferedImage logo;
    private Font font;

    public void setConfig(Config config) {
        this.config = config;
    }

    private volatile boolean paused;

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(this::loop, "AmberWare Cape Painter");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        if (thread != null) thread.interrupt();
        thread = null;
    }

    public Output take() {
        return ready.getAndSet(null);
    }

    public void recycle(Output out) {
        if (free.size() < 3) free.offer(out);
    }

    private void loop() {
        lastNanos = System.nanoTime();
        while (running) {
            if (paused) {
                try {
                    Thread.sleep(100L);
                } catch (InterruptedException e) {
                    return;
                }
                lastNanos = System.nanoTime();
                continue;
            }
            Config c = config;
            long start = System.nanoTime();
            if (c != null) {
                try {
                    paint(c, start);
                } catch (Throwable t) {
                    t.printStackTrace();
                    imageKey = "";
                }
            }
            int fps = c == null ? 10 : Math.max(5, c.fps());
            long sleepMs = 1000L / fps - (System.nanoTime() - start) / 1_000_000L;
            try {
                Thread.sleep(Math.max(2L, sleepMs));
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private Output obtain(int width, int height, int ew, int eh) {
        Output out;
        while ((out = free.poll()) != null) {
            if (out.width == width && out.height == height && out.elytraWidth == ew && out.elytraHeight == eh) return out;
        }
        return new Output(width, height, ew, eh);
    }

    private void paint(Config c, long now) {
        float dt = Math.min(0.25f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        animTime += dt * c.speed();

        resize(c.width(), c.height());
        String sk = c.shape() + w + "x" + h;
        if (!sk.equals(shapeKey)) {
            buildShape(c.shape());
            shapeKey = sk;
        }
        String ek = c.emblem() + "|" + c.emblemText() + "|" + c.emblemPosition() + "|" + c.emblemSize() + "|" + c.emblemVertical() + "|" + w;
        if (!ek.equals(emblemKey)) {
            buildEmblem(c);
            emblemKey = ek;
        }

        CapeDesigns.Design design = CapeDesigns.ALL.getOrDefault(c.design(), CapeDesigns.ALL.get("Classic"));
        boolean usesImage = c.design().equals("Classic") || c.design().equals("Custom Image");
        if (usesImage) {
            loadImage(c);
            if (imageFrames.isEmpty()) {
                frame.image = null;
            } else {
                int index = 0;
                if (imageFrames.size() > 1 && imageTotalMs > 0) {
                    long ms = (long) (animTime * 1000f) % imageTotalMs;
                    while (index < imageDelays.length - 1 && ms >= imageDelays[index]) ms -= imageDelays[index++];
                }
                frame.image = imageFrames.get(index);
                frame.imageWidth = w;
                frame.imageHeight = h;
            }
        }

        float hue = c.hueShift() + c.hueCycle() * animTime * 0.05f;
        int[] p = c.palette();
        frame.pal.set(CapePalette.shiftHue(p[0], hue), CapePalette.shiftHue(p[1], hue),
                CapePalette.shiftHue(p[2], hue), CapePalette.shiftHue(p[3], hue));
        frame.t = animTime;
        frame.scale = c.patternScale();
        frame.chromaSaturation = c.chromaSaturation();
        design.prepare(frame);

        List<String> ov = c.overlays();
        boolean shimmer = ov.contains("Shimmer"), sparkles = ov.contains("Sparkles"), scan = ov.contains("Scanlines");
        boolean vignette = ov.contains("Vignette"), pulse = ov.contains("Pulse"), grain = ov.contains("Grain");
        boolean pixelate = ov.contains("Pixelate"), holo = ov.contains("Hologram"), glitch = ov.contains("Glitch");
        float pixel = Math.max(2f, w / 14f);
        float t = animTime;
        float pulseK = pulse ? 0.85f + 0.2f * (float) Math.sin(t * 3.2f) : 1f;
        float shimmerPos = fract(t * 0.3f) * 2.4f - 0.7f;
        int grainSeed = (int) (t * 24f);
        float holoFlicker = holo ? (hash(grainSeed, 99) > 0.93f ? 0.6f : 1f) : 1f;

        boolean border = !c.borderStyle().equals("Off");
        float bw = Math.max(1f, c.borderWidth() * w / 40f);
        float[] borderCol = new float[3];
        unpack(c.borderPalette() ? 0 : c.borderColor(), borderCol);
        if (c.borderPalette()) System.arraycopy(frame.pal.c, 0, borderCol, 0, 3);

        boolean hasEmblem = !c.emblem().equals("None");
        String es = c.emblemStyle();
        boolean cutout = hasEmblem && es.equals("Cutout");
        float[] emblemCol = new float[3];
        if (c.emblemPalette()) System.arraycopy(frame.pal.c, 0, emblemCol, 0, 3);
        else unpack(c.emblemColor(), emblemCol);
        boolean star = c.emblem().equals("Star");
        float glowBeat = 0.75f + 0.25f * (float) Math.sin(t * 2.5f);

        for (int y = 0; y < h; y++) {
            float v = (y + 0.5f) / h;
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                float m = mask[i];
                if (m <= 0f) {
                    front[i * 3] = front[i * 3 + 1] = front[i * 3 + 2] = 0;
                    continue;
                }
                float u = (x + 0.5f) / w;
                float su = u, sv = v;
                if (pixelate) {
                    su = (fastFloor(x / pixel) + 0.5f) * pixel / w;
                    sv = (fastFloor(y / pixel) + 0.5f) * pixel / h;
                }
                design.shade(frame, su, sv, o);

                if (shimmer) {
                    float d = (u + v * 0.6f) - shimmerPos;
                    float k = (float) Math.exp(-d * d * 180f) * 0.55f;
                    add(frame.pal.c, k);
                }
                if (sparkles) sparkle(u, v, t);
                if (holo) {
                    float line = 0.75f + 0.25f * (float) Math.sin((v * 90f - t * 6f));
                    float lum = (o[0] + o[1] + o[2]) / 3f;
                    o[0] = (frame.pal.a[0] * 0.6f + lum * 0.6f) * line * holoFlicker;
                    o[1] = (frame.pal.a[1] * 0.6f + lum * 0.6f) * line * holoFlicker;
                    o[2] = (frame.pal.a[2] * 0.6f + lum * 0.6f) * line * holoFlicker;
                    if (fract(v * 1.3f - t * 0.4f) < 0.03f) add(frame.pal.c, 0.35f);
                }
                if (hasEmblem) applyEmblem(i, u, v, t, es, emblemCol, star, c.emblemPalette() && !es.equals("Rainbow"), glowBeat);
                if (border) applyBorder(i, u, v, t, c.borderStyle(), bw, borderCol);
                if (scan && (y & 1) == 0) mul(0.78f);
                if (scan) {
                    float bar = fract(t * 0.35f) * 1.3f - 0.15f;
                    add(frame.pal.c, (float) Math.exp(-(v - bar) * (v - bar) * 900f) * 0.25f);
                }
                if (vignette) {
                    float e = Math.min(1f, edge[i] / (w * 0.35f));
                    mul(0.55f + 0.45f * e);
                }
                if (grain) {
                    float g = (hash(x, y, grainSeed) - 0.5f) * 0.12f;
                    o[0] += g;
                    o[1] += g;
                    o[2] += g;
                }
                mul(pulseK * c.brightness());
                if (c.saturation() != 1f) {
                    float lum = o[0] * 0.299f + o[1] * 0.587f + o[2] * 0.114f;
                    o[0] = lum + (o[0] - lum) * c.saturation();
                    o[1] = lum + (o[1] - lum) * c.saturation();
                    o[2] = lum + (o[2] - lum) * c.saturation();
                }
                front[i * 3] = o[0];
                front[i * 3 + 1] = o[1];
                front[i * 3 + 2] = o[2];
            }
        }

        int ew = 64 * ELYTRA_SCALE, eh = 32 * ELYTRA_SCALE;
        Output out = obtain(w, h, ew, eh);
        int glitchShift = 0;
        boolean glitchBurst = glitch && hash(fastFloor(t * 7f), 5) > 0.62f;
        for (int y = 0; y < h; y++) {
            if (glitchBurst) {
                int band = fastFloor(y / Math.max(2f, h / 18f));
                glitchShift = hash(band, fastFloor(t * 7f)) > 0.7f ? (int) ((hash(band, 3, fastFloor(t * 7f)) - 0.5f) * w * 0.35f) : 0;
            }
            int tw = out.textureWidth, k = w / 10;
            int outside = (k + y) * tw + k;
            int inside = (k + y) * tw + 12 * k;
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                float m = mask[i];
                if (cutout && emblemAlpha[i] > 0.5f) m = 0;
                if (m <= 0f) {
                    out.cape[outside + x] = 0;
                    out.cape[inside + (w - 1 - x)] = 0;
                    continue;
                }
                int src = i;
                int rgb;
                if (glitchBurst) {
                    int sx = Math.floorMod(x + glitchShift, w);
                    int split = Math.max(1, w / 60);
                    int ri = y * w + Math.floorMod(sx + split, w), bi = y * w + Math.floorMod(sx - split, w);
                    src = y * w + sx;
                    rgb = pack(front[ri * 3], front[src * 3 + 1], front[bi * 3 + 2]);
                } else {
                    rgb = pack(front[src * 3], front[src * 3 + 1], front[src * 3 + 2]);
                }
                out.cape[outside + x] = 0xFF000000 | rgb;
                out.cape[inside + (w - 1 - x)] = 0xFF000000 | lining(c, rgb);
            }
        }
        paintEdges(c, out);

        out.hasElytra = c.elytra();
        if (c.elytra()) paintElytra(design, out, ew, eh);

        Output previous = ready.getAndSet(out);
        if (previous != null) recycle(previous);
    }

    private int lining(Config c, int rgb) {
        return switch (c.lining()) {
            case "Solid" -> c.liningColor() & 0xFFFFFF;
            case "Palette" -> pack(frame.pal.bg[0], frame.pal.bg[1], frame.pal.bg[2]);
            case "Same" -> rgb;
            default -> {
                int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
                yield ((r * 45 / 100) << 16) | ((g * 45 / 100) << 8) | (b * 45 / 100);
            }
        };
    }

    private void paintEdges(Config c, Output out) {
        int tw = out.textureWidth, k = w / 10;
        int edge = 0xFF000000 | lining(c, pack(frame.pal.a[0], frame.pal.a[1], frame.pal.a[2]));
        for (int y = 0; y < h; y++) {
            int row = (k + y) * tw;
            int left = mask[y * w] > 0 ? edge : 0, right = mask[y * w + w - 1] > 0 ? edge : 0;
            for (int x = 0; x < k; x++) {
                out.cape[row + x] = left;
                out.cape[row + 11 * k + x] = right;
            }
        }
        for (int y = 0; y < k; y++) {
            int row = y * tw;
            for (int x = 0; x < w; x++) {
                out.cape[row + k + x] = edge;
                out.cape[row + 11 * k + x] = mask[(h - 1) * w + (w - 1 - x)] > 0 ? edge : 0;
            }
        }
    }

    private void paintElytra(CapeDesigns.Design design, Output out, int ew, int eh) {
        java.util.Arrays.fill(out.elytra, 0);
        int s = ELYTRA_SCALE;
        for (int y = 0; y < 22 * s; y++) {
            for (int x = 22 * s; x < 46 * s; x++) {
                float px = x / (float) s - 22f, py = y / (float) s;
                float u = clamp01(((px % 12f) - 2f) / 10f);
                float v = clamp01((py - 2f) / 20f);
                design.shade(frame, u, v, o);
                out.elytra[y * ew + x] = 0xFF000000 | pack(o[0], o[1], o[2]);
            }
        }
    }

    private void sparkle(float u, float v, float t) {
        float cols = 7f, gx = u * cols, gy = v * 1.6f * cols;
        int cx = fastFloor(gx), cy = fastFloor(gy);
        float h = hash(cx, cy, 71);
        float life = fract(t * (0.35f + h * 0.4f) + h * 9f);
        if (life > 0.35f) return;
        float k = (float) Math.sin(life / 0.35f * Math.PI);
        float dx = Math.abs(fract(gx) - (0.2f + 0.6f * hash(cx, cy, 72)));
        float dy = Math.abs(fract(gy) - (0.2f + 0.6f * hash(cx, cy, 73)));
        float star = (float) (Math.exp(-dx * 40f) * Math.exp(-dy * 8f) + Math.exp(-dy * 40f) * Math.exp(-dx * 8f));
        add(frame.pal.c, star * k * 0.9f);
    }

    private void applyBorder(int i, float u, float v, float t, String style, float bw, float[] col) {
        float d = edge[i];
        if (d > bw * 2.5f) return;
        float ang = (float) (Math.atan2(v - 0.5f, (u - 0.5f) * 0.625f) / (Math.PI * 2) + 0.5);
        switch (style) {
            case "Glow" -> {
                float k = (float) Math.exp(-d / bw) * (0.8f + 0.3f * (float) Math.sin(t * 3f));
                if (d <= bw * 0.6f) mix(col, 0.85f);
                add(col, k * 0.9f);
            }
            case "Chase" -> {
                if (d > bw) return;
                frame.pal.cycle(ang - t * 0.4f, frame.tmp);
                float dash = fract(ang * 10f - t * 1.5f) < 0.55f ? 1f : 0.35f;
                mix(frame.tmp, dash);
            }
            case "Rainbow" -> {
                if (d > bw) return;
                CapeDesigns.hsv(ang - t * 0.3f, 0.9f, 1f, frame.tmp);
                mix(frame.tmp, 1f);
            }
            default -> {
                if (d > bw) return;
                mix(col, 1f);
            }
        }
    }

    private void applyEmblem(int i, float u, float v, float t, String style, float[] col, boolean star, boolean paletteStar, float beat) {
        float a = emblemAlpha[i];
        float glow = emblemGlow[i];
        if (a <= 0f && glow <= 0f) return;
        float[] c = frame.tmp;
        if (style.equals("Rainbow")) CapeDesigns.hsv(v * 0.8f - t * 0.35f, 0.85f, 1f, c);
        else System.arraycopy(col, 0, c, 0, 3);
        if (star) {
            float lum = emblemLum[i];
            if (paletteStar) {
                if (lum < 0.55f) CapePalette.mix(frame.pal.b, frame.pal.a, lum / 0.55f, c);
                else CapePalette.mix(frame.pal.a, frame.pal.c, (lum - 0.55f) / 0.45f, c);
            } else {
                float k = 0.35f + 0.9f * lum;
                c[0] *= k;
                c[1] *= k;
                c[2] *= k;
            }
        }
        switch (style) {
            case "Glow" -> {
                mul(1f - clamp01(glow * 1.6f) * 0.35f);
                add(c, glow * 0.9f * beat);
                mix(c, a);
            }
            case "Outline" -> {
                float ring = clamp01(glow * 3.5f - a * 3f);
                mix(c, ring);
            }
            case "Engraved" -> {
                mul(1f - a * 0.55f);
                float rim = clamp01(glow * 2f - a);
                add(c, rim * 0.35f);
            }
            case "Cutout" -> {
                float rim = clamp01(glow * 2.2f - a * 1.5f);
                add(c, rim * 0.8f);
            }
            default -> {
                mul(1f - clamp01(glow * 1.6f) * 0.5f);
                mix(c, a);
            }
        }
    }

    private void resize(int width, int height) {
        if (width == w && height == h) return;
        w = width;
        h = height;
        mask = new float[w * h];
        edge = new float[w * h];
        front = new float[w * h * 3];
        emblemAlpha = new float[w * h];
        emblemLum = new float[w * h];
        emblemGlow = new float[w * h];
        shapeKey = emblemKey = imageKey = "";
    }

    private void buildShape(String shape) {
        for (int y = 0; y < h; y++) {
            float v = (y + 0.5f) / h;
            for (int x = 0; x < w; x++) {
                float u = (x + 0.5f) / w;
                float c = Math.abs(u * 2f - 1f);
                boolean keep = switch (shape) {
                    case "Rounded" -> {
                        float r = 0.25f, rx = Math.max(0, c - (1 - 2 * r)) / (2 * r), ry = Math.max(0, v - (1 - r * 0.625f)) / (r * 0.625f);
                        yield rx * rx + ry * ry <= 1f;
                    }
                    case "Pointed" -> v < 0.76f + 0.24f * (1f - c);
                    case "Swallowtail" -> v < 1f - 0.26f * (1f - c);
                    case "Tattered" -> {
                        float edgeLine = 0.86f + 0.12f * noise(u * 9f, 3.7f) + 0.05f * noise(u * 31f, 8.1f);
                        boolean hole = v > 0.55f && noise(u * 11f, v * 17f) > 0.83f - (v - 0.55f) * 0.25f;
                        yield v < edgeLine && !hole;
                    }
                    case "Scalloped" -> v < 0.93f + 0.06f * (float) Math.cos(u * Math.PI * 2 * 3);
                    case "Tassels" -> v < 0.88f || (fract(u * 11f) < 0.45f && v < 0.985f);
                    case "Shredded" -> v < 0.62f || fract(u * 6f) < 0.8f && v < 0.62f + 0.36f * (0.6f + 0.4f * hash(fastFloor(u * 6f), 4));
                    default -> true;
                };
                mask[y * w + x] = keep ? 1f : 0f;
            }
        }
        float inf = 1e6f;
        for (int i = 0; i < mask.length; i++) edge[i] = mask[i] > 0 ? inf : 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (edge[i] == 0) continue;
                float d = Math.min(x + 1, y + 1);
                if (x > 0) d = Math.min(d, edge[i - 1] + 1);
                if (y > 0) d = Math.min(d, edge[i - w] + 1);
                if (x > 0 && y > 0) d = Math.min(d, edge[i - w - 1] + 1.414f);
                if (x < w - 1 && y > 0) d = Math.min(d, edge[i - w + 1] + 1.414f);
                edge[i] = d;
            }
        }
        for (int y = h - 1; y >= 0; y--) {
            for (int x = w - 1; x >= 0; x--) {
                int i = y * w + x;
                if (edge[i] == 0) continue;
                float d = Math.min(edge[i], Math.min(w - x, h - y));
                if (x < w - 1) d = Math.min(d, edge[i + 1] + 1);
                if (y < h - 1) d = Math.min(d, edge[i + w] + 1);
                if (x < w - 1 && y < h - 1) d = Math.min(d, edge[i + w + 1] + 1.414f);
                if (x > 0 && y < h - 1) d = Math.min(d, edge[i + w - 1] + 1.414f);
                edge[i] = d;
            }
        }
    }

    private void buildEmblem(Config c) {
        java.util.Arrays.fill(emblemAlpha, 0);
        java.util.Arrays.fill(emblemLum, 0);
        java.util.Arrays.fill(emblemGlow, 0);
        if (c.emblem().equals("None")) return;

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setComposite(AlphaComposite.SrcOver);

        float cy = switch (c.emblemPosition()) {
            case "Top" -> 0.24f;
            case "Bottom" -> 0.74f;
            default -> 0.47f;
        };
        if (c.emblem().equals("Star")) {
            BufferedImage star = logo();
            if (star != null) {
                int size = Math.round(w * 0.75f * c.emblemSize());
                g.drawImage(star, (w - size) / 2, Math.round(cy * h - size / 2f), size, size, null);
            }
        } else {
            String text = c.emblem().equals("Text") ? c.emblemText() : "AmberWare";
            if (text == null || text.isBlank()) text = "AmberWare";
            Font base = font();
            boolean vertical = c.emblemVertical();
            float room = (vertical ? h * 0.82f : w * 0.88f) * c.emblemSize();
            Font f = base.deriveFont(Font.BOLD, 100f);
            g.setFont(f);
            FontMetrics fm = g.getFontMetrics();
            float fit = Math.min(room / Math.max(1, fm.stringWidth(text)) * 100f, (vertical ? w * 0.42f : h * 0.2f) * c.emblemSize() / fm.getAscent() * 100f);
            g.setFont(base.deriveFont(Font.BOLD, Math.max(4f, fit)));
            fm = g.getFontMetrics();
            int tw = fm.stringWidth(text);
            g.setColor(java.awt.Color.WHITE);
            float baseline = (fm.getAscent() - fm.getDescent()) / 2f;
            if (vertical) {
                g.translate(w / 2f, cy * h);
                g.rotate(Math.PI / 2);
                drawBold(g, text, -tw / 2f, baseline);
            } else {
                drawBold(g, text, (w - tw) / 2f, cy * h + baseline);
            }
        }
        g.dispose();

        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            emblemAlpha[i] = ((p >>> 24) & 0xFF) / 255f;
            emblemLum[i] = (((p >> 16) & 0xFF) * 0.299f + ((p >> 8) & 0xFF) * 0.587f + (p & 0xFF) * 0.114f) / 255f;
        }
        int r = Math.max(2, w / 28);
        blur(emblemAlpha, emblemGlow, r);
        float[] tmp = new float[emblemGlow.length];
        blur(emblemGlow, tmp, r);
        System.arraycopy(tmp, 0, emblemGlow, 0, tmp.length);
    }

    private static void drawBold(Graphics2D g, String text, float x, float y) {
        java.awt.Shape outline = g.getFont().createGlyphVector(g.getFontRenderContext(), text).getOutline(x, y);
        g.fill(outline);
        g.setStroke(new java.awt.BasicStroke(Math.max(0.6f, g.getFont().getSize2D() * 0.055f),
                java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        g.draw(outline);
    }

    private void blur(float[] src, float[] dst, int r) {
        float[] tmp = new float[src.length];
        for (int y = 0; y < h; y++) {
            float sum = 0;
            for (int x = -r; x <= r; x++) sum += src[y * w + Math.max(0, Math.min(w - 1, x))];
            for (int x = 0; x < w; x++) {
                tmp[y * w + x] = sum / (2 * r + 1);
                sum += src[y * w + Math.min(w - 1, x + r + 1)] - src[y * w + Math.max(0, x - r)];
            }
        }
        for (int x = 0; x < w; x++) {
            float sum = 0;
            for (int y = -r; y <= r; y++) sum += tmp[Math.max(0, Math.min(h - 1, y)) * w + x];
            for (int y = 0; y < h; y++) {
                dst[y * w + x] = sum / (2 * r + 1);
                sum += tmp[Math.min(h - 1, y + r + 1) * w + x] - tmp[Math.max(0, y - r) * w + x];
            }
        }
    }

    private Font font() {
        if (font == null) {
            try (InputStream in = CapeArt.class.getResourceAsStream("/assets/amberware/fonts/proximabd.ttf")) {
                font = in == null ? new Font("SansSerif", Font.BOLD, 12) : Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (Exception e) {
                font = new Font("SansSerif", Font.BOLD, 12);
            }
        }
        return font;
    }

    private BufferedImage logo() {
        if (logo == null) {
            try (InputStream in = CapeArt.class.getResourceAsStream("/assets/amberware/textures/menu/logo.png")) {
                if (in != null) logo = ImageIO.read(in);
            } catch (Exception ignored) {
            }
        }
        return logo;
    }

    private void loadImage(Config c) {
        boolean classic = c.design().equals("Classic");
        Path file = c.imageFile();
        String key = (classic ? "classic" : String.valueOf(file)) + "|" + w + "x" + h
                + (classic || file == null ? "" : "|" + lastModified(file));
        if (key.equals(imageKey)) return;
        imageKey = key;
        imageFrames.clear();
        imageDelays = new int[0];
        imageTotalMs = 0;

        List<BufferedImage> frames = new ArrayList<>();
        List<Integer> delays = new ArrayList<>();
        try {
            if (classic) {
                try (InputStream in = CapeArt.class.getResourceAsStream("/assets/amberware/textures/capes/cape.png")) {
                    if (in != null) frames.add(ImageIO.read(in));
                }
            } else if (file != null && Files.isRegularFile(file)) {
                if (file.getFileName().toString().toLowerCase().endsWith(".gif")) readGif(file, frames, delays);
                else frames.add(ImageIO.read(file.toFile()));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        frames.removeIf(java.util.Objects::isNull);
        if (frames.isEmpty()) return;

        int[] d = new int[frames.size()];
        for (int i = 0; i < frames.size(); i++) {
            BufferedImage src = frames.get(i);
            int sw = src.getWidth(), sh = src.getHeight();
            int x0 = 0, y0 = 0, x1 = sw, y1 = sh;
            if (Math.abs(sw - sh * 2) <= sw / 32) {
                x0 = sw / 64;
                y0 = sh / 32;
                x1 = sw * 11 / 64;
                y1 = sh * 17 / 32;
            }
            BufferedImage scaled = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = scaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    (x1 - x0) < w ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, w, h, x0, y0, x1, y1, null);
            g.dispose();
            imageFrames.add(scaled.getRGB(0, 0, w, h, null, 0, w));
            d[i] = i < delays.size() ? Math.max(20, delays.get(i)) : 100;
            imageTotalMs += d[i];
        }
        imageDelays = d;
    }

    private static long lastModified(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (Exception e) {
            return 0;
        }
    }

    private static void readGif(Path file, List<BufferedImage> frames, List<Integer> delays) throws Exception {
        try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
            Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
            if (!readers.hasNext()) return;
            ImageReader reader = readers.next();
            reader.setInput(in);
            int count = reader.getNumImages(true);
            BufferedImage canvas = null;
            for (int i = 0; i < count && i < 400; i++) {
                BufferedImage part = reader.read(i);
                IIOMetadata meta = reader.getImageMetadata(i);
                Node root = meta.getAsTree("javax_imageio_gif_image_1.0");
                int left = 0, top = 0, delay = 10;
                String disposal = "none";
                for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
                    NamedNodeMap at = n.getAttributes();
                    if (n.getNodeName().equals("ImageDescriptor")) {
                        left = Integer.parseInt(at.getNamedItem("imageLeftPosition").getNodeValue());
                        top = Integer.parseInt(at.getNamedItem("imageTopPosition").getNodeValue());
                    } else if (n.getNodeName().equals("GraphicControlExtension")) {
                        delay = Integer.parseInt(at.getNamedItem("delayTime").getNodeValue());
                        disposal = at.getNamedItem("disposalMethod").getNodeValue();
                    }
                }
                if (canvas == null) {
                    int cw = Math.max(reader.getWidth(0), left + part.getWidth());
                    int ch = Math.max(reader.getHeight(0), top + part.getHeight());
                    canvas = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB);
                }
                BufferedImage before = disposal.equals("restoreToPrevious") ? copy(canvas) : null;
                Graphics2D g = canvas.createGraphics();
                g.drawImage(part, left, top, null);
                g.dispose();
                frames.add(copy(canvas));
                delays.add(delay * 10);
                if (disposal.equals("restoreToBackgroundColor")) {
                    Graphics2D clear = canvas.createGraphics();
                    clear.setComposite(AlphaComposite.Clear);
                    clear.fillRect(left, top, part.getWidth(), part.getHeight());
                    clear.dispose();
                } else if (before != null) {
                    canvas = before;
                }
            }
            reader.dispose();
        }
    }

    private static BufferedImage copy(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private void add(float[] c, float k) {
        o[0] += c[0] * k;
        o[1] += c[1] * k;
        o[2] += c[2] * k;
    }

    private void mix(float[] c, float k) {
        o[0] += (c[0] - o[0]) * k;
        o[1] += (c[1] - o[1]) * k;
        o[2] += (c[2] - o[2]) * k;
    }

    private void mul(float k) {
        o[0] *= k;
        o[1] *= k;
        o[2] *= k;
    }

    private static void unpack(int rgb, float[] out) {
        out[0] = ((rgb >> 16) & 0xFF) / 255f;
        out[1] = ((rgb >> 8) & 0xFF) / 255f;
        out[2] = (rgb & 0xFF) / 255f;
    }

    private static int pack(float r, float g, float b) {
        int ri = (int) (clamp01(r) * 255f + 0.5f);
        int gi = (int) (clamp01(g) * 255f + 0.5f);
        int bi = (int) (clamp01(b) * 255f + 0.5f);
        return (ri << 16) | (gi << 8) | bi;
    }
}
