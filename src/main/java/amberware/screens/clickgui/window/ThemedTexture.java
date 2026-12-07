package amberware.screens.clickgui.window;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;

import java.awt.Color;
import java.io.InputStream;

public final class ThemedTexture {
    private static final long MIN_INTERVAL_MS = 60L;

    private final Identifier source;
    private final Identifier tinted;
    private final float sourceHue;
    private final float sourceSat;
    private final int downscale;

    private int[] pixels;
    private int width;
    private int height;
    private MipTexture texture;
    private int appliedRgb = Integer.MIN_VALUE;
    private long lastRecolor;
    private boolean failed;

    public ThemedTexture(Identifier source, Identifier tinted, float sourceHue, float sourceSat, int downscale) {
        this.source = source;
        this.tinted = tinted;
        this.sourceHue = sourceHue;
        this.sourceSat = sourceSat;
        this.downscale = downscale == 2 ? 2 : 1;
    }

    public Identifier get(Color accent) {
        if (failed) return source;
        if (pixels == null && !load()) return source;

        int rgb = accent.getRGB() & 0xFFFFFF;
        long now = System.currentTimeMillis();
        if (rgb != appliedRgb && (appliedRgb == Integer.MIN_VALUE || now - lastRecolor >= MIN_INTERVAL_MS)) {
            recolor(accent);
            appliedRgb = rgb;
            lastRecolor = now;
        }
        return tinted;
    }

    public Identifier source() {
        return source;
    }

    private boolean load() {
        MinecraftClient client = MinecraftClient.getInstance();
        try (InputStream in = client.getResourceManager().open(source);
             NativeImage full = NativeImage.read(in)) {
            int fw = full.getWidth(), fh = full.getHeight();
            int[] src = full.copyPixelsArgb();
            if (downscale == 2) {
                width = fw / 2;
                height = fh / 2;
                pixels = new int[width * height];
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        pixels[y * width + x] = average(src, fw, fh, x * 2, y * 2);
                    }
                }
            } else {
                width = fw;
                height = fh;
                pixels = src;
            }
            texture = new MipTexture(width, height);
            client.getTextureManager().registerTexture(tinted, texture);
            return true;
        } catch (Exception e) {
            System.err.println("[AmberWare] Themed texture " + source + " unavailable: " + e);
            failed = true;
            pixels = null;
            return false;
        }
    }

    private static int average(int[] src, int stride, int rows, int x, int y) {
        float a = 0f, r = 0f, g = 0f, b = 0f;
        for (int dy = 0; dy < 2; dy++) {
            for (int dx = 0; dx < 2; dx++) {
                int c = src[Math.min(y + dy, rows - 1) * stride + Math.min(x + dx, stride - 1)];
                float ca = (c >>> 24) / 255f;
                a += ca;
                r += ((c >> 16) & 0xFF) * ca;
                g += ((c >> 8) & 0xFF) * ca;
                b += (c & 0xFF) * ca;
            }
        }
        if (a <= 0f) return 0;
        return (Math.round(a / 4f * 255f) << 24) | (Math.round(r / a) << 16) | (Math.round(g / a) << 8) | Math.round(b / a);
    }

    private void recolor(Color accent) {
        float[] target = Color.RGBtoHSB(accent.getRed(), accent.getGreen(), accent.getBlue(), null);
        float hueShift = target[0] - sourceHue;
        float satScale = target[1] / sourceSat;
        float[] hsb = new float[3];

        int[] out = new int[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i];
            int a = c >>> 24;
            if (a == 0) continue;
            Color.RGBtoHSB((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, hsb);
            float h = hsb[0] + hueShift;
            h -= (float) Math.floor(h);
            float s = Math.min(1f, hsb[1] * satScale);
            out[i] = (a << 24) | (Color.HSBtoRGB(h, s, hsb[2]) & 0xFFFFFF);
        }
        texture.write(out, width, height);
    }

    private static final class MipTexture extends AbstractTexture {
        MipTexture(int width, int height) {
            int levels = 1;
            while ((width >> levels) > 0 && (height >> levels) > 0) levels++;
            glTexture = RenderSystem.getDevice().createTexture(() -> "amberware themed texture",
                    GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, TextureFormat.RGBA8,
                    width, height, 1, levels);
            glTextureView = RenderSystem.getDevice().createTextureView(glTexture);
        }

        void write(int[] argb, int w, int h) {
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            int levels = glTexture.getMipLevels();
            for (int level = 0; level < levels; level++) {
                try (NativeImage image = new NativeImage(w, h, false)) {
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) image.setColorArgb(x, y, argb[y * w + x]);
                    }
                    encoder.writeToTexture(glTexture, image, level, 0, 0, 0, w, h, 0, 0);
                }
                if (level + 1 < levels) {
                    int nw = Math.max(1, w / 2), nh = Math.max(1, h / 2);
                    int[] next = new int[nw * nh];
                    for (int y = 0; y < nh; y++) {
                        for (int x = 0; x < nw; x++) next[y * nw + x] = average(argb, w, h, x * 2, y * 2);
                    }
                    argb = next;
                    w = nw;
                    h = nh;
                }
            }
        }
    }
}
