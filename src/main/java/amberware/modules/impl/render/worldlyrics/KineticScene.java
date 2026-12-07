package amberware.modules.impl.render.worldlyrics;

import amberware.modules.impl.render.combatfx.ScreenPoint;
import amberware.util.sounds.media.SyncedLyrics;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public final class KineticScene {
    private static final long GROUP_GAP_MS = 420L;
    private static final float FADE_OUT = 0.34f;

    private static final class Phrase {
        final List<SyncedLyrics.Word> words;
        final Vec3d anchor;
        final long start;
        long hideAt = Long.MAX_VALUE;

        Phrase(List<SyncedLyrics.Word> words, Vec3d anchor) {
            this.words = words;
            this.anchor = anchor;
            this.start = words.get(0).startMs();
        }

        long sungUntil() {
            return words.get(words.size() - 1).endMs();
        }
    }

    private final List<Phrase> phrases = new ArrayList<>();
    private final List<Vec3d> recent = new ArrayList<>();
    private final Random random = new Random();
    private SyncedLyrics lyrics;
    private int nextLine, nextWord;
    private long lastTime = Long.MIN_VALUE;

    public void reset() {
        phrases.clear();
        recent.clear();
        lyrics = null;
        lastTime = Long.MIN_VALUE;
    }

    public void render(SyncedLyrics lyrics, long timeMs, LyricLook look) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || lyrics == null || lyrics.isEmpty() || lyrics.instrumental()) {
            reset();
            return;
        }
        if (lyrics != this.lyrics || timeMs < lastTime - 1500L || timeMs > lastTime + 5000L) {
            phrases.clear();
            this.lyrics = lyrics;
            seek(timeMs);
        }
        lastTime = timeMs;
        spawnDue(mc, timeMs, look);
        prefetch(look);

        long now = System.nanoTime();
        int visible = 0;
        for (int i = phrases.size() - 1; i >= 0; i--) {
            Phrase p = phrases.get(i);
            if (p.hideAt == Long.MAX_VALUE && timeMs > p.sungUntil() + 1800L) p.hideAt = now;
            if (p.hideAt != Long.MAX_VALUE && now > p.hideAt + (long) (FADE_OUT * 1e9)) continue;
            if (++visible > look.maxOnScreen()) p.hideAt = Math.min(p.hideAt, now);
        }
        Iterator<Phrase> it = phrases.iterator();
        while (it.hasNext()) {
            Phrase p = it.next();
            if (p.hideAt != Long.MAX_VALUE && now > p.hideAt + (long) (FADE_OUT * 1e9) + 50_000_000L) {
                it.remove();
                continue;
            }
            draw(p, timeMs, now, look);
        }
    }

    private void seek(long timeMs) {
        nextLine = 0;
        nextWord = 0;
        List<SyncedLyrics.Line> lines = lyrics.lines();
        while (nextLine < lines.size()) {
            List<SyncedLyrics.Word> words = SyncedLyrics.wordsOf(lines.get(nextLine));
            if (!lines.get(nextLine).isBreak()) {
                while (nextWord < words.size() && words.get(nextWord).endMs() < timeMs) nextWord++;
                if (nextWord < words.size()) return;
            }
            nextLine++;
            nextWord = 0;
        }
    }

    private void spawnDue(MinecraftClient mc, long timeMs, LyricLook look) {
        List<SyncedLyrics.Line> lines = lyrics.lines();
        while (nextLine < lines.size()) {
            SyncedLyrics.Line line = lines.get(nextLine);
            List<SyncedLyrics.Word> words = SyncedLyrics.wordsOf(line);
            if (line.isBreak() || nextWord >= words.size()) {
                nextLine++;
                nextWord = 0;
                continue;
            }
            if (words.get(nextWord).startMs() > timeMs) return;
            List<SyncedLyrics.Word> group = new ArrayList<>();
            float weight = 0f;
            while (nextWord < words.size()) {
                SyncedLyrics.Word w = words.get(nextWord);
                float cost = SyncedLyrics.isCjkWord(w.text()) ? 0.3f : 1f;
                if (!group.isEmpty()) {
                    SyncedLyrics.Word prev = group.get(group.size() - 1);
                    if (weight + cost > look.wordsTogether() + 0.01f) break;
                    if (w.startMs() - prev.endMs() > GROUP_GAP_MS || endsPhrase(prev.text())) break;
                }
                group.add(w);
                weight += cost;
                nextWord++;
            }
            if (laterWordDue(timeMs) && timeMs - group.get(group.size() - 1).endMs() > CATCH_UP_MS) continue;
            for (Phrase p : phrases) {
                if (p.hideAt == Long.MAX_VALUE) p.hideAt = System.nanoTime() + (long) (look.stay() * 1e9);
            }
            phrases.add(new Phrase(List.copyOf(group), place(mc, look)));
            if (laterWordDue(timeMs)) return;
        }
    }

    private static final long CATCH_UP_MS = 900L;

    private boolean laterWordDue(long timeMs) {
        List<SyncedLyrics.Line> lines = lyrics.lines();
        int li = nextLine, wi = nextWord;
        while (li < lines.size()) {
            List<SyncedLyrics.Word> ws = SyncedLyrics.wordsOf(lines.get(li));
            if (!lines.get(li).isBreak() && wi < ws.size()) return ws.get(wi).startMs() <= timeMs;
            li++;
            wi = 0;
        }
        return false;
    }

    private static boolean endsPhrase(String word) {
        String t = word.stripTrailing();
        if (t.isEmpty()) return false;
        char c = t.charAt(t.length() - 1);
        return c == ',' || c == '.' || c == '!' || c == '?' || c == ';' || c == ':'
                || c == '、' || c == '。' || c == '！' || c == '？' || c == '，';
    }

    private void prefetch(LyricLook look) {
        List<SyncedLyrics.Line> lines = lyrics.lines();
        int li = nextLine, wi = nextWord, count = 0;
        while (li < lines.size() && count < 8) {
            List<SyncedLyrics.Word> ws = SyncedLyrics.wordsOf(lines.get(li));
            if (lines.get(li).isBreak() || wi >= ws.size()) {
                li++;
                wi = 0;
                continue;
            }
            String shown = look.shown(ws.get(wi).text());
            if (!shown.isEmpty()) WordSprites.prefetch(shown, look.font(), look.tracking(), 40f * look.size());
            wi++;
            count++;
        }
    }

    private Vec3d place(MinecraftClient mc, LyricLook look) {
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d eye = camera.getCameraPos();
        float vFov = mc.options.getFov().getValue();
        float aspect = (float) mc.getWindow().getFramebufferWidth() / Math.max(1, mc.getWindow().getFramebufferHeight());
        float hFov = (float) Math.toDegrees(2.0 * Math.atan(Math.tan(Math.toRadians(vFov / 2.0)) * aspect));
        float halfYaw = hFov * 0.5f * 0.78f * MathHelper.clamp(look.spread(), 0.1f, 1f);
        float minD = Math.min(look.minDistance(), look.maxDistance()), maxD = Math.max(look.minDistance(), look.maxDistance());

        Vec3d best = null;
        double bestScore = -1.0;
        for (int attempt = 0; attempt < 12; attempt++) {
            float yawOff = (random.nextFloat() * 2f - 1f) * halfYaw;
            float dist = minD + random.nextFloat() * (maxD - minD);
            Vec3d spot = look.terrain()
                    ? groundSpot(mc, eye, camera.getYaw() + yawOff, dist, look)
                    : eye.add(Vec3d.fromPolar(camera.getPitch() + (random.nextFloat() * 2f - 1f) * vFov * 0.25f,
                    camera.getYaw() + yawOff).multiply(dist)).add(0, look.groundHeight(), 0);
            if (spot == null || !inView(camera, eye, spot, vFov * 0.4f, hFov * 0.45f)) continue;
            double score = 99.0;
            for (Vec3d r : recent) score = Math.min(score, r.distanceTo(spot));
            if (score > bestScore) {
                bestScore = score;
                best = spot;
            }
            if (score > 2.2) break;
        }
        if (best == null) {
            Vec3d dir = Vec3d.fromPolar(camera.getPitch() + (random.nextFloat() - 0.5f) * 12f,
                    camera.getYaw() + (random.nextFloat() * 2f - 1f) * halfYaw * 0.7f);
            best = eye.add(dir.multiply((minD + maxD) / 2f));
        }
        recent.add(best);
        if (recent.size() > 4) recent.remove(0);
        return best;
    }

    private Vec3d groundSpot(MinecraftClient mc, Vec3d eye, float yaw, float dist, LyricLook look) {
        Vec3d flat = Vec3d.fromPolar(0f, yaw);
        Vec3d target = eye.add(flat.multiply(dist));
        BlockHitResult wall = mc.world.raycast(new RaycastContext(eye, target, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, mc.player));
        if (wall.getType() != HitResult.Type.MISS) {
            double d = wall.getPos().distanceTo(eye) - 0.7;
            if (d < 1.2) return null;
            target = eye.add(flat.multiply(d));
        }
        BlockHitResult ground = mc.world.raycast(new RaycastContext(target.add(0, 2.5, 0), target.add(0, -12, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, mc.player));
        double groundY = ground.getType() == HitResult.Type.MISS ? eye.y - 1.62 : ground.getPos().y;
        Vec3d spot = new Vec3d(target.x, groundY + 0.7 + random.nextDouble() * 1.0 + look.groundHeight(), target.z);
        BlockPos pos = BlockPos.ofFloored(spot);
        if (!mc.world.getBlockState(pos).getCollisionShape(mc.world, pos).isEmpty()) spot = spot.add(0, 1.0, 0);
        return spot;
    }

    private static boolean inView(Camera camera, Vec3d eye, Vec3d spot, float halfPitch, float halfYaw) {
        Vec3d d = spot.subtract(eye);
        double horizontal = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, horizontal));
        return Math.abs(MathHelper.wrapDegrees(yaw - camera.getYaw())) <= halfYaw
                && Math.abs(pitch - camera.getPitch()) <= halfPitch;
    }

    private void draw(Phrase p, long timeMs, long now, LyricLook look) {
        float[] screen = ScreenPoint.project(p.anchor);
        if (screen == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        double dist = Math.max(0.5, mc.gameRenderer.getCamera().getCameraPos().distanceTo(p.anchor));
        float base = MathHelper.clamp(ScreenPoint.pixelsPerBlock(p.anchor) * 0.24f * look.size()
                * (float) Math.sqrt(dist / 3.5), 5f, 110f);

        float out = p.hideAt == Long.MAX_VALUE ? 0f : MathHelper.clamp((now - p.hideAt) / 1e9f / FADE_OUT, 0f, 1f);
        int n = p.words.size();
        WordSprites.Sprite[] sprites = new WordSprites.Sprite[n];
        float[] sizes = new float[n];
        float total = 0f;
        for (int i = 0; i < n; i++) {
            SyncedLyrics.Word w = p.words.get(i);
            long dur = w.endMs() - w.startMs();
            float hold = dur > 600L ? MathHelper.clamp((timeMs - w.startMs()) / (float) dur, 0f, 1f) : 0f;
            sizes[i] = base * (1f + look.holdGrowth() * 0.7f * hold * hold * (3f - 2f * hold));
            String shown = look.shown(w.text());
            sprites[i] = shown.isEmpty() ? null : WordSprites.get(shown, look.font(), look.tracking(), sizes[i]);
            if (sprites[i] != null) total += sprites[i].textWidth() * SpriteDraw.scale(sprites[i], sizes[i]);
            if (i < n - 1) total += gap(p.words.get(i), p.words.get(i + 1), base);
        }

        int active = -1;
        for (int i = 0; i < n; i++) if (timeMs >= p.words.get(i).startMs()) active = i;
        boolean singing = active >= 0 && timeMs <= p.words.get(active).endMs() + 150L;
        float x = screen[0] - total / 2f;
        float cy = screen[1];
        int totalLetters = 0;
        for (WordSprites.Sprite s : sprites) if (s != null) totalLetters += s.letterStart().length;
        int letterOffset = 0;

        for (int i = 0; i < n; i++) {
            WordSprites.Sprite s = sprites[i];
            SyncedLyrics.Word w = p.words.get(i);
            if (s == null) {
                x += i < n - 1 ? gap(w, p.words.get(i + 1), base) : 0f;
                continue;
            }
            float size = sizes[i];
            float wordW = s.textWidth() * SpriteDraw.scale(s, size);
            if (timeMs >= w.startMs()) {
                boolean isActive = i == active && singing;
                int colour = isActive || !look.dimSung() ? look.textColour() : look.sungColour();
                drawWord(s, x, cy, size, w, timeMs, look, colour, isActive, out, letterOffset, totalLetters);
            }
            letterOffset += s.letterStart().length;
            x += wordW + (i < n - 1 ? gap(w, p.words.get(i + 1), base) : 0f);
        }
    }

    private static float gap(SyncedLyrics.Word a, SyncedLyrics.Word b, float base) {
        return SyncedLyrics.isCjkWord(a.text()) && SyncedLyrics.isCjkWord(b.text()) && !a.text().endsWith(" ") ? base * 0.08f : base * 0.6f;
    }

    private void drawWord(WordSprites.Sprite s, float left, float cy, float size, SyncedLyrics.Word w, long timeMs,
                          LyricLook look, int colour, boolean active, float out, int letterOffset, int totalLetters) {
        int letters = s.letterStart().length;
        long dur = Math.max(1L, w.endMs() - w.startMs());
        long since = timeMs - w.startMs();
        float revealMs = Math.min(dur * 0.7f, 90f + 45f * letters);
        boolean type = !look.reveal().equals("Fade");
        float revealed = type ? MathHelper.clamp(since / revealMs, 0f, 1f) * letters : letters;
        float fade = type ? 1f : MathHelper.clamp(since / 170f, 0f, 1f);
        float a = fade * look.opacity();

        if (look.glow() && (active || look.glowSung())) {
            float g = look.glowStrength() * (active ? 1f : 0.3f);
            if (look.flash()) g *= 1f + 1.6f * (float) Math.exp(-since / 220.0);
            if (look.pulse() && active) g *= 0.86f + 0.14f * MathHelper.sin(timeMs / 1000f * 6.5f);
            float shown = MathHelper.clamp(revealed / letters, 0f, 1f) * (1f - out);
            SpriteDraw.glow(s, left, cy, size, look.glowSize(), look.glowColour(), g * shown * a * 0.85f);
        }

        boolean whole = revealed >= letters && out <= 0f && !look.reveal().equals("Pop");
        if (whole) {
            SpriteDraw.text(s, left, cy, size, colour, a);
            return;
        }
        float[] alpha = new float[letters], lift = new float[letters], grow = new float[letters];
        for (int i = 0; i < letters; i++) {
            float in = MathHelper.clamp(revealed - i, 0f, 1f);
            float order = totalLetters <= 1 ? 0f : (letterOffset + i) / (float) (totalLetters - 1);
            float leave = MathHelper.clamp(out * 1.8f - order * 0.8f, 0f, 1f);
            alpha[i] = in * (1f - leave) * a;
            lift[i] = (1f - in) * size * 0.25f + leave * size * 0.22f;
            grow[i] = look.reveal().equals("Pop") ? 1f + (1f - in) * 0.45f : 1f;
        }
        SpriteDraw.letters(s, left, cy, size, colour, alpha, lift, grow);
    }
}
