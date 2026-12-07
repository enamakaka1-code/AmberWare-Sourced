package amberware.modules.impl.render.worldlyrics;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class WordSprites {
    public record Sprite(Identifier text, Identifier glow, int width, int height, int pad, float fontPx,
                         float[] letterStart, float[] letterEnd, float textWidth) {}

    private record Built(String key, int[] text, int[] glow, int width, int height, int pad, float fontPx,
                         float[] letterStart, float[] letterEnd, float textWidth) {}

    private static final int[] STEPS = {32, 64, 128};
    private static final int MAX_SPRITES = 140;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AmberWare-LyricSprites");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private static final Map<String, Sprite> READY = new LinkedHashMap<>(64, 0.75f, true);
    private static final Map<String, Boolean> PENDING = new HashMap<>();
    private static final ConcurrentLinkedQueue<Built> DONE = new ConcurrentLinkedQueue<>();
    private static final Map<String, Font> FONTS = new HashMap<>();
    private static int serial;

    private WordSprites() {}

    public static Sprite get(String word, String font, float tracking, float screenPx) {
        upload();
        float physical = screenPx * amberware.util.render.Render2D.getFixedGuiScale();
        int want = STEPS[STEPS.length - 1];
        for (int step : STEPS) {
            if (step >= physical * 0.9f) {
                want = step;
                break;
            }
        }
        Sprite exact = request(word, font, tracking, want);
        if (exact != null) return exact;
        for (int step : STEPS) {
            Sprite any = READY.get(key(word, font, tracking, step));
            if (any != null) return any;
        }
        return null;
    }

    public static void prefetch(String word, String font, float tracking, float screenPx) {
        get(word, font, tracking, screenPx);
    }

    private static Sprite request(String word, String font, float tracking, int step) {
        String key = key(word, font, tracking, step);
        Sprite sprite = READY.get(key);
        if (sprite != null || PENDING.containsKey(key)) return sprite;
        PENDING.put(key, Boolean.TRUE);
        WORKER.execute(() -> {
            try {
                DONE.add(build(key, word, font, tracking, step));
            } catch (Throwable t) {
                DONE.add(new Built(key, null, null, 0, 0, 0, 0, null, null, 0));
            }
        });
        return null;
    }

    private static String key(String word, String font, float tracking, int step) {
        return font + '\u0000' + Math.round(tracking * 100) + '\u0000' + step + '\u0000' + word;
    }

    private static void upload() {
        Built b;
        MinecraftClient mc = MinecraftClient.getInstance();
        while ((b = DONE.poll()) != null) {
            PENDING.remove(b.key());
            if (b.text() == null) continue;
            int n = ++serial;
            Identifier textId = Identifier.of("amberware", "lyric_word/t" + n);
            Identifier glowId = Identifier.of("amberware", "lyric_word/g" + n);
            mc.getTextureManager().registerTexture(textId, texture(b.text(), b.width(), b.height()));
            mc.getTextureManager().registerTexture(glowId, texture(b.glow(), b.width(), b.height()));
            READY.put(b.key(), new Sprite(textId, glowId, b.width(), b.height(), b.pad(), b.fontPx(),
                    b.letterStart(), b.letterEnd(), b.textWidth()));
            while (READY.size() > MAX_SPRITES) {
                String eldest = READY.keySet().iterator().next();
                Sprite old = READY.remove(eldest);
                mc.getTextureManager().destroyTexture(old.text());
                mc.getTextureManager().destroyTexture(old.glow());
            }
        }
    }

    private static NativeImageBackedTexture texture(int[] argb, int w, int h) {
        NativeImage image = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) image.setColorArgb(x, y, argb[y * w + x]);
        }
        NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> "amberware lyric word", image);
        texture.upload();
        return texture;
    }

    private static Built build(String key, String word, String fontName, float tracking, int px) {
        Font font = awtFont(fontName).deriveFont((float) px);
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        pg.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);

        int[] cps = word.codePoints().toArray();
        int n = cps.length;
        String[] glyphs = new String[n];
        Font[] fonts = new Font[n];
        float[] advances = new float[n];
        float textWidth = 0f;
        int ascent = 0, descent = 0;
        for (int i = 0; i < n; i++) {
            glyphs[i] = new String(Character.toChars(cps[i]));
            fonts[i] = font.canDisplay(cps[i]) ? font : fallback(cps[i], px);
            FontMetrics fm = pg.getFontMetrics(fonts[i]);
            advances[i] = (float) fm.getStringBounds(glyphs[i], pg).getWidth();
            ascent = Math.max(ascent, fm.getAscent());
            descent = Math.max(descent, fm.getDescent());
            textWidth += advances[i] + (i < n - 1 ? tracking * px : 0f);
        }
        pg.dispose();

        int pad = Math.round(px * 0.7f);
        int w = Math.max(1, (int) Math.ceil(textWidth) + pad * 2);
        int h = Math.max(1, ascent + descent + pad * 2);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setColor(java.awt.Color.WHITE);
        float[] start = new float[n], end = new float[n];
        float cursor = pad;
        for (int i = 0; i < n; i++) {
            start[i] = i == 0 ? 0f : cursor - tracking * px * 0.5f;
            g.setFont(fonts[i]);
            g.drawString(glyphs[i], cursor, pad + ascent);
            cursor += advances[i] + tracking * px;
            end[i] = i == n - 1 ? w : cursor - tracking * px * 0.5f;
        }
        g.dispose();

        int[] text = img.getRGB(0, 0, w, h, null, 0, w);
        float[] alpha = new float[w * h];
        for (int i = 0; i < alpha.length; i++) alpha[i] = (text[i] >>> 24) / 255f;
        float[] tight = blur(alpha, w, h, Math.max(1, Math.round(px * 0.07f)));
        float[] wide = blur(alpha, w, h, Math.max(2, Math.round(px * 0.26f)));
        int[] glow = new int[w * h];
        for (int i = 0; i < glow.length; i++) {
            float a = Math.min(1f, tight[i] * 1.6f + wide[i] * 1.25f);
            glow[i] = (Math.round(a * 255f) << 24) | 0xFFFFFF;
        }
        return new Built(key, text, glow, w, h, pad, px, start, end, textWidth);
    }

    private static float[] blur(float[] src, int w, int h, int r) {
        float[] a = src.clone(), b = new float[src.length];
        for (int pass = 0; pass < 3; pass++) {
            boxH(a, b, w, h, r);
            boxV(b, a, w, h, r);
        }
        return a;
    }

    private static void boxH(float[] src, float[] dst, int w, int h, int r) {
        float norm = 1f / (r * 2 + 1);
        for (int y = 0; y < h; y++) {
            int row = y * w;
            float sum = 0f;
            for (int x = -r; x <= r; x++) sum += src[row + Math.max(0, Math.min(w - 1, x))];
            for (int x = 0; x < w; x++) {
                dst[row + x] = sum * norm;
                sum += src[row + Math.min(w - 1, x + r + 1)] - src[row + Math.max(0, x - r)];
            }
        }
    }

    private static void boxV(float[] src, float[] dst, int w, int h, int r) {
        float norm = 1f / (r * 2 + 1);
        for (int x = 0; x < w; x++) {
            float sum = 0f;
            for (int y = -r; y <= r; y++) sum += src[Math.max(0, Math.min(h - 1, y)) * w + x];
            for (int y = 0; y < h; y++) {
                dst[y * w + x] = sum * norm;
                sum += src[Math.min(h - 1, y + r + 1) * w + x] - src[Math.max(0, y - r) * w + x];
            }
        }
    }

    private static final String[] FALLBACKS = {
            "Bahnschrift", "Segoe UI", "Yu Gothic UI", "Yu Gothic", "Meiryo", "Microsoft YaHei", "Malgun Gothic",
            "Nirmala UI", "Segoe UI Symbol", "SansSerif"
    };
    private static final Map<String, Font> FALLBACK_FONTS = new HashMap<>();

    private static Font fallback(int codePoint, int px) {
        synchronized (FALLBACK_FONTS) {
            for (String name : FALLBACKS) {
                Font f = FALLBACK_FONTS.computeIfAbsent(name, n -> new Font(n, Font.BOLD, 12));
                if (!name.equals("SansSerif") && !f.getFamily().equalsIgnoreCase(name) && !f.getFontName().toLowerCase().contains(name.toLowerCase())) continue;
                if (f.canDisplay(codePoint)) return f.deriveFont((float) px);
            }
        }
        return new Font("SansSerif", Font.BOLD, px);
    }

    private static Font awtFont(String name) {
        synchronized (FONTS) {
            return FONTS.computeIfAbsent(name, n -> {
                String file = switch (n) {
                    case "Tech" -> "michroma";
                    case "Round" -> "kronaone";
                    case "Client" -> "proximabd";
                    default -> "syncopate";
                };
                try (InputStream in = WordSprites.class.getResourceAsStream("/assets/amberware/fonts/" + file + ".ttf")) {
                    if (in != null) return Font.createFont(Font.TRUETYPE_FONT, in);
                } catch (Exception ignored) {
                }
                return new Font("SansSerif", Font.BOLD, 12);
            });
        }
    }
}
