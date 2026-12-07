package amberware.modules.impl.render.worldlyrics;

import amberware.modules.impl.render.combatfx.ScreenPoint;
import amberware.util.sounds.media.SyncedLyrics;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.List;

public final class LineScene {
    private Vec3d anchor;
    private int index = Integer.MIN_VALUE;
    private long changedAt;
    private SyncedLyrics lyrics;

    public void reset() {
        anchor = null;
        index = Integer.MIN_VALUE;
        lyrics = null;
    }

    public void render(SyncedLyrics lyrics, long timeMs, LyricLook look, float dt) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || lyrics == null || lyrics.isEmpty() || lyrics.instrumental()) {
            reset();
            return;
        }
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d target = camera.getCameraPos().add(Vec3d.fromPolar(camera.getPitch(), camera.getYaw()).multiply(look.lineDistance()))
                .add(0, look.lineHeight(), 0);
        anchor = anchor == null ? target : anchor.add(target.subtract(anchor).multiply(1f - (float) Math.exp(-dt * 3.2f)));

        int current = lyrics.indexAt(timeMs);
        if (lyrics != this.lyrics || current != index) {
            this.lyrics = lyrics;
            index = current;
            changedAt = System.nanoTime();
        }
        if (current < 0 || lyrics.lines().get(current).isBreak()) return;

        float[] screen = ScreenPoint.project(anchor);
        if (screen == null) return;
        float size = MathHelper.clamp(ScreenPoint.pixelsPerBlock(anchor) * 0.2f * look.size(), 5f, 90f);
        float fadeIn = MathHelper.clamp((System.nanoTime() - changedAt) / 1e9f / 0.2f, 0f, 1f);
        drawLine(lyrics.lines().get(current), timeMs, screen[0], screen[1], size, look, fadeIn * look.opacity(), true);
        if (look.nextLine() && current + 1 < lyrics.lines().size() && !lyrics.lines().get(current + 1).isBreak()) {
            drawLine(lyrics.lines().get(current + 1), timeMs, screen[0], screen[1] + size * 1.25f, size * 0.62f, look,
                    0.4f * fadeIn * look.opacity(), false);
        }
    }

    private void drawLine(SyncedLyrics.Line line, long timeMs, float cx, float cy, float size, LyricLook look,
                          float alpha, boolean live) {
        List<SyncedLyrics.Word> words = SyncedLyrics.wordsOf(line);
        WordSprites.Sprite[] sprites = new WordSprites.Sprite[words.size()];
        float gap = size * 0.5f, total = 0f;
        for (int i = 0; i < words.size(); i++) {
            String shown = look.shown(words.get(i).text());
            sprites[i] = shown.isEmpty() ? null : WordSprites.get(shown, look.font(), look.tracking(), size);
            if (sprites[i] != null) total += sprites[i].textWidth() * SpriteDraw.scale(sprites[i], size);
            if (i < words.size() - 1) total += spaceAfter(words, i, gap);
        }
        float x = cx - total / 2f;
        for (int i = 0; i < words.size(); i++) {
            WordSprites.Sprite s = sprites[i];
            if (s == null) {
                x += spaceAfter(words, i, gap);
                continue;
            }
            float w = s.textWidth() * SpriteDraw.scale(s, size);
            SyncedLyrics.Word word = words.get(i);
            float progress = live ? word.progress(timeMs) : 0f;
            boolean active = live && progress > 0f && timeMs <= word.endMs() + 150L;
            if (look.glow() && (active || (look.glowSung() && progress >= 1f))) {
                float g = look.glowStrength() * (active ? 1f : 0.3f);
                if (look.flash()) g *= 1f + 1.4f * (float) Math.exp(-(timeMs - word.startMs()) / 220.0);
                if (look.pulse() && active) g *= 0.86f + 0.14f * MathHelper.sin(timeMs / 1000f * 6.5f);
                SpriteDraw.glow(s, x, cy, size, look.glowSize(), look.glowColour(), g * alpha * 0.8f);
            }
            int dim = look.dimSung() ? look.sungColour() : look.textColour();
            SpriteDraw.text(s, x, cy, size, dim, alpha * (live ? 0.55f : 1f));
            if (live) SpriteDraw.textPart(s, x, cy, size, progress, look.textColour(), alpha);
            x += w + spaceAfter(words, i, gap);
        }
    }

    private static float spaceAfter(List<SyncedLyrics.Word> words, int i, float gap) {
        if (i >= words.size() - 1) return 0f;
        SyncedLyrics.Word a = words.get(i), b = words.get(i + 1);
        return SyncedLyrics.isCjkWord(a.text()) && SyncedLyrics.isCjkWord(b.text()) && !a.text().endsWith(" ") ? gap * 0.15f : gap;
    }
}
