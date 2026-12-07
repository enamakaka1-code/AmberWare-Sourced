package amberware.modules.impl.render;

import javazoom.jl.decoder.JavaLayerException;
import javazoom.jl.player.JavaSoundAudioDevice;
import javazoom.jl.player.Player;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import amberware.Initialization;
import amberware.events.api.EventHandler;
import amberware.events.impl.DrawEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ButtonSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class AdminEvent extends ModuleStructure {
    static final Map<String, String> SONGS = Map.of(
            "Treat Jew Better", "treat_jew_better.mp3",
            "Hava Nagila", "hava_nagila.mp3",
            "YES!", "yes.mp3",
            "MOSSAD", "mossad.mp3");
    static final String FLAG = "flag.png";
    static final String STICKER = "yes.png";
    static final String SMALL_STICKER = "yes_small.png";
    static final int STICKERS = 3;

    final SelectSetting song = new SelectSetting("Song", "Shuffle plays a random song after each one")
            .value("Shuffle", "Treat Jew Better", "Hava Nagila", "YES!", "MOSSAD")
            .selected("Shuffle");
    final SliderSettings flagSize = new SliderSettings("Flag size", "Width of the floating flag")
            .range(40, 200).setValue(110);
    final SliderSettings spinSpeed = new SliderSettings("Spin speed", "Degrees per second")
            .range(0, 360).setValue(90);
    final SliderSettings volume = new SliderSettings("Volume", "Music volume in percent; also follows Minecraft's Master volume")
            .range(0, 100).setValue(20);
    final BooleanSetting stickers = new BooleanSetting("YES! stickers", "Show the YES! pictures").setValue(true);
    final ButtonSetting reroll = new ButtonSetting("Move stickers", "Pick new random spots for the YES! pictures");
    final BooleanSetting disco = new BooleanSetting("Disco", "Full light show: beams, disco ball, pop lights, confetti, strobe").setValue(true);
    final SliderSettings intensity = new SliderSettings("Chaos", "How hard the light show goes (percent)")
            .range(0, 100).setValue(100);
    final SliderSettings strobeRate = new SliderSettings("Strobe rate", "White flashes per second; keep at 3 or less around anyone sensitive to flashing lights")
            .range(0, 10).setValue(3);

    final Random random = new Random();
    final List<float[]> stickerSpots = new ArrayList<>();
    Identifier flagTexture, stickerTexture, smallTexture;
    float flagAspect = 1.5f, stickerAspect = 1.75f;
    boolean mediaLoaded;
    String missing = "";

    volatile Player player;
    Thread musicThread;
    volatile boolean playing;
    volatile float audioLevel;
    float beat, popTimer;
    long lastFrame;
    final List<Confetti> confetti = new ArrayList<>();
    final List<float[]> pops = new ArrayList<>();
    Identifier glowTexture, beamTexture, pixelTexture;
    long startedAt;

    public AdminEvent() {
        super("Admin Event", "Spinning flag, event music and YES! stickers", ModuleCategory.RENDER);
        reroll.setRunnable(() -> stickerSpots.clear());
        reroll.setButtonName("Move stickers");
        settings(song, volume, disco, intensity, strobeRate, flagSize, spinSpeed, stickers, reroll);
    }

    public static Path mediaFolder() {
        return mc.runDirectory.toPath().resolve("AmberWare").resolve("admin_event");
    }

    @Override
    public void activate() {
        mediaLoaded = false;
        missing = "";
        loadMedia();
        stickerSpots.clear();
        if (!missing.isEmpty()) return;
        startMusic();
    }

    @Override
    public void deactivate() {
        stopMusic();
    }

    @Override
    public void setState(boolean state) {
        super.setState(state);
        if (!state) stopMusic();
    }

    @EventHandler
    public void onDraw(DrawEvent event) {
        if (!mediaLoaded) loadMedia();

        float sw = Render2D.getFixedScaledWidth();
        float sh = Render2D.getFixedScaledHeight();
        if (!missing.isEmpty()) {
            Fonts.BOLD.drawCentered("Admin Event: missing " + missing + " in " + mediaFolder(), sw / 2f, 20f, 6f, 0xFFFF6B6B);
            return;
        }
        if (!playing) return;

        long now = System.currentTimeMillis();
        float t = (now - startedAt) / 1000f;
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float target = Math.min(1f, audioLevel * 2.6f);
        beat += (target - beat) * (target > beat ? 0.6f : Math.min(1f, dt * 5f));

        if (disco.isValue()) drawDisco(sw, sh, t, dt);
        if (stickers.isValue()) drawStickers(sw, sh);
        drawFlag(sw, sh, t);
    }

    private void drawFlag(float sw, float sh, float t) {
        float w = flagSize.getValue() * (1f + 0.12f * beat);
        float h = w / flagAspect;
        float cx = sw / 2f + (float) Math.sin(t * 0.55f) * (sw / 2f - w * 0.75f);
        float cy = sh / 2f + (float) Math.sin(t * 0.83f + 1.2f) * (sh / 2f - h * 1.1f)
                + (float) Math.sin(t * 3.1f) * 6f;
        float rotation = (t * spinSpeed.getValue()) % 360f;
        if (disco.isValue()) {
            float g = w * 2.2f;
            tex(glowTexture, cx - g / 2f, cy - g / 2f, g, g, argb(0.5f + 0.3f * beat, 1f, 1f, 1f), 0f);
            Render2D.rect(cx - w * 0.60f, cy - h * 0.70f, w * 1.20f, h * 1.40f, argb(0.45f, 0f, 0f, 0f), 10f);
        }
        tex(flagTexture, cx - w / 2f, cy - h / 2f, w, h, 0xFFFFFFFF, rotation);
    }

    private static final class Confetti {
        float x, y, vx, vy, rot, vrot, w, h, hue;
    }

    private void drawDisco(float sw, float sh, float t, float dt) {
        ensureDiscoTextures();
        float k = intensity.getValue() / 100f;
        if (k <= 0f) return;
        float hueBase = (t * 0.60f) % 1f;
        float ballR = 34f + 6f * beat;
        float bx = sw / 2f, by = 104f;
        float diag = (float) Math.hypot(sw, sh);

        Render2D.rect(0, 0, sw, sh, hsb(hueBase, 0.9f, 1f, (0.20f + 0.30f * beat) * k));

        int wedges = 14;
        for (int i = 0; i < wedges; i++) {
            float ww = 90f + 70f * beat;
            tex(pixelTexture, sw / 2f - ww / 2f, sh / 2f - diag / 2f, ww, diag,
                    hsb(hueBase + i / (float) wedges, 0.95f, 1f, (0.15f + 0.15f * beat) * k),
                    t * 42f + i * (360f / wedges));
        }

        int stripes = 26;
        float spacing = diag / stripes;
        float scroll = (t * 130f) % (spacing * 2f);
        for (int i = -1; i < stripes; i++) {
            tex(pixelTexture, sw / 2f - diag / 2f + i * spacing * 2f + scroll, sh / 2f - diag / 2f, spacing, diag,
                    hsb(hueBase + 0.5f + i * 0.02f, 1f, 1f, 0.15f * k), 35f);
        }

        int cols = 20, rows = 12;
        float cw = sw / cols, chh = sh / rows;
        boolean inv = ((int) (t * 9f)) % 2 == 0;
        for (int gx = 0; gx < cols; gx++) {
            for (int gy = 0; gy < rows; gy++) {
                if (((gx + gy) % 2 == 0) != inv) continue;
                Render2D.rect(gx * cw, gy * chh, cw, chh, hsb(hueBase + (gx + gy) * 0.03f, 0.85f, 1f, 0.13f * k));
            }
        }

        for (int i = 0; i < 6; i++) {
            float phase = ((t * 1.6f) + i / 6f) % 1f;
            float r = phase * diag * 0.8f;
            Render2D.outline(bx - r, by - r, r * 2f, r * 2f, 3f + 5f * beat,
                    hsb(hueBase + i * 0.17f, 1f, 1f, (1f - phase) * 0.7f * k), r);
        }

        for (int i = 0; i < 10; i++) {
            float phase = ((t * 0.9f) + i / 10f) % 1f;
            float sq = phase * diag;
            Render2D.outline(sw / 2f - sq / 2f, sh / 2f - sq / 2f, sq, sq, 2f + 3f * beat,
                    hsb(hueBase + 0.3f + i * 0.1f, 1f, 1f, (1f - phase) * 0.55f * k), 0f);
        }

        int beams = 14;
        float len = sh * 1.25f;
        for (int i = 0; i < beams; i++) {
            float ox = sw * (i + 0.5f) / beams;
            float swing = (float) Math.sin(t * (0.9f + i * 0.17f) + i * 1.3f) * 38f;
            float theta = (float) Math.toRadians(swing);
            float bw = 70f + 50f * beat;
            float cx = ox + (len / 2f) * (float) -Math.sin(theta);
            float cy = (len / 2f) * (float) Math.cos(theta);
            float hue = (hueBase + i / (float) beams) % 1f;
            tex(beamTexture, cx - bw / 2f, cy - len / 2f, bw, len, hsb(hue, 0.9f, 1f, (0.5f + 0.45f * beat) * k), swing);
        }

        popTimer += dt * (6f + 26f * beat) * k;
        while (popTimer >= 1f) {
            popTimer -= 1f;
            pops.add(new float[]{random.nextFloat() * sw, random.nextFloat() * sh, 60f + random.nextFloat() * 170f, random.nextFloat(), t});
        }
        pops.removeIf(p -> t - p[4] > 0.7f);
        for (float[] p : pops) {
            float life = (t - p[4]) / 0.7f;
            float size = p[2] * (0.6f + life * 0.8f);
            tex(glowTexture, p[0] - size / 2f, p[1] - size / 2f, size, size, hsb(p[3], 0.8f, 1f, (1f - life) * 0.8f * k), 0f);
        }

        int lasers = 34;
        float laserLen = (float) Math.hypot(sw, sh);
        for (int i = 0; i < lasers; i++) {
            float angle = t * (i % 2 == 0 ? 55f : -40f) + i * (360f / lasers);
            double a = Math.toRadians(angle);
            float lx = bx + (laserLen / 2f) * (float) -Math.sin(a);
            float ly = by + (laserLen / 2f) * (float) Math.cos(a);
            float lw = 2f + 2f * beat;
            tex(pixelTexture, lx - lw / 2f, ly - laserLen / 2f, lw, laserLen,
                    hsb((hueBase + i * 0.13f) % 1f, 1f, 1f, (0.45f + 0.5f * beat) * k), angle);
        }

        for (int i = 0; i < 70; i++) {
            double a = t * (0.55f + (i % 5) * 0.12f) + i * 2.399;
            float rx = sw * (0.18f + (i % 7) * 0.06f), ry = sh * (0.14f + (i % 6) * 0.07f);
            float px = bx + (float) Math.cos(a) * rx, py = by + 60f + (float) Math.sin(a) * ry;
            float size = 14f + (i % 4) * 6f + 10f * beat;
            tex(glowTexture, px - size / 2f, py - size / 2f, size, size, hsb((hueBase + i * 0.05f) % 1f, 0.25f, 1f, 0.9f * k), 0f);
        }

        float halo = ballR * 6f;
        tex(glowTexture, bx - halo / 2f, by - halo / 2f, halo, halo, hsb(hueBase + 0.5f, 0.4f, 1f, (0.5f + 0.4f * beat) * k), 0f);
        Render2D.rect(bx - 0.5f, 0, 1f, by - ballR, 0xCCBBBBBB);
        Render2D.rect(bx - ballR, by - ballR, ballR * 2, ballR * 2, 0xFF3A3A44, ballR);
        int grid = 7;
        float cell = ballR * 2f / grid;
        for (int gx = 0; gx < grid; gx++) {
            for (int gy = 0; gy < grid; gy++) {
                float fx = bx - ballR + gx * cell, fy = by - ballR + gy * cell;
                float dx = fx + cell / 2f - bx, dy = fy + cell / 2f - by;
                if (dx * dx + dy * dy > (ballR - cell * 0.35f) * (ballR - cell * 0.35f)) continue;
                float flicker = 0.5f + 0.5f * (float) Math.sin(t * 9f + gx * 1.7f + gy * 2.3f);
                boolean glint = flicker > 0.92f;
                int c = glint ? 0xFFFFFFFF : hsb((hueBase + (gx + gy) * 0.07f) % 1f, 0.35f, 0.55f + 0.45f * flicker, 1f);
                Render2D.rect(fx + 0.6f, fy + 0.6f, cell - 1.2f, cell - 1.2f, c, 1f);
            }
        }

        while (confetti.size() < 320) confetti.add(newConfetti(sw, sh, true));
        for (Confetti c : confetti) {
            c.vy += 40f * dt;
            c.x += (c.vx + (float) Math.sin(t * 3f + c.hue * 20f) * 25f) * dt;
            c.y += c.vy * dt;
            c.rot += c.vrot * dt;
            if (c.y > sh + 20f || c.x < -30f || c.x > sw + 30f) {
                Confetti fresh = newConfetti(sw, sh, false);
                c.x = fresh.x; c.y = fresh.y; c.vx = fresh.vx; c.vy = fresh.vy; c.hue = fresh.hue;
            }
            tex(pixelTexture, c.x, c.y, c.w, c.h, hsb(c.hue, 0.85f, 1f, 0.95f * k), c.rot);
        }

        float[][] corners = {{0f, 0f}, {sw, 0f}, {0f, sh}, {sw, sh}};
        for (float[] corner : corners) {
            for (int i = 0; i < 9; i++) {
                float rw = 5f + 3f * beat;
                tex(pixelTexture, corner[0] - rw / 2f, corner[1] - diag / 2f, rw, diag,
                        hsb(hueBase + i * 0.11f, 1f, 1f, 0.33f * k), t * 30f + i * 20f);
            }
        }

        for (float y = (t * 70f) % 4f; y < sh; y += 4f) {
            Render2D.rect(0, y, sw, 1.5f, argb(0.17f * k, 0f, 0f, 0f));
        }

        float rate = strobeRate.getValue();
        if (rate > 0f && ((t * rate) % 1f) < 0.22f) {
            Render2D.rect(0, 0, sw, sh, argb((0.22f + 0.2f * beat) * k, 1f, 1f, 1f));
        }
        if (rate > 0f && ((t * rate * 1.7f) % 1f) < 0.12f) {
            Render2D.rect(0, 0, sw, sh, hsb(hueBase + 0.5f, 1f, 1f, 0.3f * k));
        }

        float edge = 10f + 26f * beat;
        int c1 = hsb(hueBase, 1f, 1f, 0.9f * k), c2 = hsb((hueBase + 0.33f) % 1f, 1f, 1f, 0.9f * k);
        int c3 = hsb((hueBase + 0.66f) % 1f, 1f, 1f, 0.9f * k), clear = c1 & 0x00FFFFFF;
        Render2D.gradientRect(0, 0, sw, edge, new int[]{c1, c2, c2 & 0x00FFFFFF, clear}, 0);
        Render2D.gradientRect(0, sh - edge, sw, edge, new int[]{c3 & 0x00FFFFFF, clear, c1, c3}, 0);
        Render2D.gradientRect(0, 0, edge, sh, new int[]{c1, clear, c3 & 0x00FFFFFF, c3}, 0);
        Render2D.gradientRect(sw - edge, 0, edge, sh, new int[]{c2 & 0x00FFFFFF, c2, c1, clear}, 0);
    }

    private Confetti newConfetti(float sw, float sh, boolean anywhere) {
        Confetti c = new Confetti();
        c.x = random.nextFloat() * sw;
        c.y = anywhere ? random.nextFloat() * sh : -10f - random.nextFloat() * 40f;
        c.vx = (random.nextFloat() - 0.5f) * 40f;
        c.vy = 30f + random.nextFloat() * 70f;
        c.rot = random.nextFloat() * 360f;
        c.vrot = (random.nextFloat() - 0.5f) * 720f;
        c.w = 3f + random.nextFloat() * 4f;
        c.h = 6f + random.nextFloat() * 6f;
        c.hue = random.nextFloat();
        return c;
    }

    private static void tex(Identifier id, float x, float y, float w, float h, int color, float rotation) {
        Initialization.getInstance().getManager().getRenderCore().getTexturePipeline().drawTexture(id,
                x, y, w, h, 0, 0, 1, 1, new int[]{color, color, color, color}, new float[]{0, 0, 0, 0}, 1f, rotation);
    }

    private static int hsb(float h, float s, float b, float alpha) {
        int rgb = java.awt.Color.HSBtoRGB(h, s, b) & 0xFFFFFF;
        return (Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f) << 24) | rgb;
    }

    private static int argb(float a, float r, float g, float b) {
        return (Math.round(Math.max(0f, Math.min(1f, a)) * 255f) << 24)
                | (Math.round(r * 255f) << 16) | (Math.round(g * 255f) << 8) | Math.round(b * 255f);
    }

    private void ensureDiscoTextures() {
        if (glowTexture != null) return;
        glowTexture = generated("glow", 128, 128, (x, y) -> {
            double dx = (x + 0.5) / 64.0 - 1, dy = (y + 0.5) / 64.0 - 1;
            double r = Math.min(1, Math.sqrt(dx * dx + dy * dy));
            return Math.pow(1 - r, 2.2);
        });
        beamTexture = generated("beam", 64, 256, (x, y) -> {
            double across = 1 - Math.abs((x + 0.5) / 32.0 - 1);
            double along = 1 - (y + 0.5) / 256.0;
            return Math.pow(across, 1.6) * Math.pow(along, 1.3);
        });
        pixelTexture = generated("pixel", 4, 4, (x, y) -> 1.0);
    }

    private interface AlphaFn {
        double at(int x, int y);
    }

    private static Identifier generated(String name, int w, int h, AlphaFn alpha) {
        NativeImage img = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int a = (int) Math.round(Math.max(0, Math.min(1, alpha.at(x, y))) * 255);
                img.setColorArgb(x, y, (a << 24) | 0xFFFFFF);
            }
        }
        Identifier id = Identifier.of("amberware", "admin_event/" + name);
        mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "amberware admin event " + name, img));
        return id;
    }

    private void drawStickers(float sw, float sh) {
        if (stickerSpots.isEmpty()) placeStickers(sw, sh);
        for (int i = 0; i < stickerSpots.size(); i++) {
            float[] s = stickerSpots.get(i);
            if (disco.isValue() && glowTexture != null) {
                float gw = s[2] * 1.9f, gh = s[3] * 2.4f;
                tex(glowTexture, s[0] + s[2] / 2f - gw / 2f, s[1] + s[3] / 2f - gh / 2f, gw, gh, argb(0.5f + 0.3f * beat, 1f, 1f, 1f), 0f);
                Render2D.rect(s[0] - s[2] * 0.10f, s[1] - s[3] * 0.10f, s[2] * 1.20f, s[3] * 1.20f, argb(0.45f, 0f, 0f, 0f), 8f);
            }
            Render2D.texture(i == stickerSpots.size() - 1 ? smallTexture : stickerTexture, s[0], s[1], s[2], s[3], 0xFFFFFFFF);
        }
    }

    private void placeStickers(float sw, float sh) {
        stickerSpots.clear();
        for (int i = 0; i <= STICKERS; i++) {
            boolean small = i == STICKERS;
            float w = small ? 56f : 110f;
            float h = small ? 56f : w / stickerAspect;
            float[] spot = null;
            for (int attempt = 0; attempt < 40 && spot == null; attempt++) {
                float[] c = {8 + random.nextFloat() * Math.max(1, sw - w - 16), 8 + random.nextFloat() * Math.max(1, sh - h - 16), w, h};
                boolean clear = stickerSpots.stream().noneMatch(o ->
                        c[0] < o[0] + o[2] + 8 && o[0] < c[0] + c[2] + 8 && c[1] < o[1] + o[3] + 8 && o[1] < c[1] + c[3] + 8);
                if (clear || attempt == 39) spot = c;
            }
            stickerSpots.add(spot);
        }
    }

    private void loadMedia() {
        mediaLoaded = true;
        List<String> absent = new ArrayList<>();
        for (String f : new String[]{FLAG, STICKER, SMALL_STICKER}) {
            if (!Files.exists(mediaFolder().resolve(f))) absent.add(f);
        }
        if (SONGS.values().stream().noneMatch(f -> Files.exists(mediaFolder().resolve(f)))) absent.add("songs");
        if (!absent.isEmpty()) {
            missing = String.join(", ", absent);
            return;
        }
        try {
            BufferedImage flag = readImage(FLAG);
            BufferedImage sticker = readImage(STICKER);
            flagAspect = flag.getWidth() / (float) flag.getHeight();
            stickerAspect = sticker.getWidth() / (float) sticker.getHeight();
            flagTexture = register("flag", flag, 400);
            stickerTexture = register("sticker", sticker, 240);
            smallTexture = register("sticker_small", readImage(SMALL_STICKER), 128);
        } catch (Exception e) {
            missing = e.getMessage();
        }
    }

    private static BufferedImage readImage(String name) throws java.io.IOException {
        BufferedImage image = ImageIO.read(mediaFolder().resolve(name).toFile());
        if (image == null) throw new java.io.IOException(name + " (not a real PNG/JPG, re-save it as PNG)");
        return image;
    }

    private static Identifier register(String name, BufferedImage image, int maxWidth) throws Exception {
        BufferedImage img = image;
        if (image.getWidth() > maxWidth) {
            int h = Math.round(image.getHeight() * maxWidth / (float) image.getWidth());
            img = new BufferedImage(maxWidth, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.drawImage(image.getScaledInstance(maxWidth, h, Image.SCALE_AREA_AVERAGING), 0, 0, null);
            g.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        NativeImage nativeImage = NativeImage.read(new ByteArrayInputStream(out.toByteArray()));
        Identifier id = Identifier.of("amberware", "admin_event/" + name);
        mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "amberware admin event " + name, nativeImage));
        return id;
    }

    private void startMusic() {
        stopMusic();
        playing = true;
        startedAt = System.currentTimeMillis();
        musicThread = new Thread(() -> {
            String last = null;
            java.util.Set<String> broken = new java.util.HashSet<>();
            while (playing) {
                Path file = nextSong(last, broken);
                if (file == null) break;
                last = file.getFileName().toString();
                long start = System.currentTimeMillis();
                boolean failed = false;
                try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
                    Player p = new Player(in, new VolumeDevice(this::gain, level -> audioLevel = level));
                    player = p;
                    p.play();
                } catch (Exception e) {
                    failed = true;
                } finally {
                    player = null;
                }
                if (playing && (failed || System.currentTimeMillis() - start < 1000)) broken.add(last);
            }
            if (playing && !broken.isEmpty()) {
                missing = "a playable " + String.join(", ", broken) + " (not a real MP3, convert it)";
            }
            playing = false;
        }, "AmberWare Admin Event music");
        musicThread.setDaemon(true);
        musicThread.start();
    }

    private Path nextSong(String last, java.util.Set<String> broken) {
        if (!song.isSelected("Shuffle")) {
            String name = SONGS.get(song.getSelected());
            Path chosen = mediaFolder().resolve(name);
            return Files.exists(chosen) && !broken.contains(name) ? chosen : null;
        }
        List<Path> available = new ArrayList<>();
        for (String f : SONGS.values()) {
            Path p = mediaFolder().resolve(f);
            if (Files.exists(p) && !broken.contains(f)) available.add(p);
        }
        if (available.size() > 1) available.removeIf(p -> p.getFileName().toString().equals(last));
        return available.isEmpty() ? null : available.get(random.nextInt(available.size()));
    }

    private void stopMusic() {
        playing = false;
        Player p = player;
        if (p != null) p.close();
        if (musicThread != null) musicThread.interrupt();
        musicThread = null;
    }

    private float gain() {
        float master = mc.options != null ? (float) mc.options.getSoundVolume(net.minecraft.sound.SoundCategory.MASTER) : 1f;
        return Math.max(0f, Math.min(1f, volume.getValue() / 100f * master));
    }

    private static final class VolumeDevice extends JavaSoundAudioDevice {
        private final java.util.function.Supplier<Float> gain;
        private final java.util.function.Consumer<Float> level;
        private short[] buffer = new short[0];

        VolumeDevice(java.util.function.Supplier<Float> gain, java.util.function.Consumer<Float> level) {
            this.gain = gain;
            this.level = level;
        }

        @Override
        protected void writeImpl(short[] samples, int offs, int len) throws JavaLayerException {
            float g = gain.get();
            double sum = 0;
            for (int i = 0; i < len; i++) {
                double s = samples[offs + i] / 32768.0;
                sum += s * s;
            }
            level.accept(len > 0 ? (float) Math.sqrt(sum / len) : 0f);
            if (buffer.length < len) buffer = new short[len];
            for (int i = 0; i < len; i++) buffer[i] = (short) (samples[offs + i] * g);
            super.writeImpl(buffer, 0, len);
        }
    }
}
