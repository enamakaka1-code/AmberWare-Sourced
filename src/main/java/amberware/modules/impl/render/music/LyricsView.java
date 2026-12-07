package amberware.modules.impl.render.music;

import amberware.util.render.font.Font;
import amberware.util.render.font.Fonts;
import amberware.util.sounds.media.LyricsService;
import amberware.util.sounds.media.SyncedLyrics;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

import static amberware.modules.impl.render.music.HudCanvas.lerpColor;
import static amberware.modules.impl.render.music.HudCanvas.withAlpha;

public final class LyricsView {
    private static Font FONT = Fonts.BOLD;
    private static final String BREAK = "♪";
    private static final float SWAP_SECONDS = 0.24f;
    private static final long MIN_GAP_MS = 3500L;

    public enum Highlight { OFF, SWEEP, WORD, POP, GLOW }

    public record Style(int text, int accent, Highlight highlight, boolean centered, float alpha, boolean gapDots,
                        boolean outline) {
        public Style(int text, int accent, Highlight highlight, boolean centered, float alpha, boolean gapDots) {
            this(text, accent, highlight, centered, alpha, gapDots, false);
        }
    }

    private record Placed(SyncedLyrics.Word word, int row, float x, float width) {
    }

    private record Layout(List<Placed> words, float[] rowWidths) {
        int rows() {
            return rowWidths.length;
        }
    }

    private SyncedLyrics laidOut;
    private Font laidOutFont;
    private float laidOutWidth = -1f, laidOutSize = -1f, laidOutScale = -1f;
    private final List<Layout> layouts = new ArrayList<>();
    private float[] tops = new float[0];
    private float scroll = Float.NaN;
    private float smoothIndex;
    private float gapOpen;

    private SyncedLyrics lineLyrics;
    private int lineIndex = Integer.MIN_VALUE;
    private boolean lineGap;
    private long changedAtNanos;
    private int previousIndex = -1;
    private boolean previousGap;

    public static void setFont(Font font) {
        FONT = font == null ? Fonts.BOLD : font;
    }

    public static String statusText(SyncedLyrics lyrics, LyricsService.Status status) {
        if (lyrics != null && lyrics.instrumental()) return "Instrumental " + BREAK;
        if (lyrics != null && !lyrics.isEmpty()) return null;
        return switch (status) {
            case LOADING -> "Finding lyrics…";
            case NOT_FOUND -> "No lyrics for this song";
            case ERROR -> "Couldn't reach the lyrics server";
            default -> "";
        };
    }

    public static boolean hasLines(SyncedLyrics lyrics) {
        return lyrics != null && !lyrics.instrumental() && !lyrics.isEmpty();
    }

    public void drawScroll(HudCanvas c, SyncedLyrics lyrics, LyricsService.Status status, long timeMs, long durationMs,
                           float x, float y, float w, float h, float size, Style style, float dt) {
        float rowH = size * 1.62f;
        String message = statusText(lyrics, status);
        if (message != null) {
            scroll = Float.NaN;
            float mw = c.width(Fonts.REGULAR, message, size * 0.9f);
            float mx = style.centered() ? x + (w - mw) / 2f : x;
            c.text(Fonts.REGULAR, message, mx, y + (h - size * 0.9f) / 2f, size * 0.9f,
                    withAlpha(style.text(), 0.5f * style.alpha()));
            return;
        }

        layout(c, lyrics, w, size);
        int current = lyrics.indexAt(timeMs);
        float gap = style.gapDots() && lyrics.synced() ? lyrics.gapProgress(timeMs, MIN_GAP_MS) : -1f;
        float k = Math.min(1f, dt * 8.5f);
        gapOpen += ((gap >= 0f ? 1f : 0f) - gapOpen) * k;

        int dotsAfter = current;
        float dotsRow = rowH * 1.1f * gapOpen;
        float target;
        if (current < 0) {
            target = tops.length > 0 ? tops[0] - rowH * (1.0f - 0.5f * gapOpen) : 0f;
        } else {
            float bottom = tops[current] + layouts.get(current).rows() * rowH;
            target = gapOpen > 0.01f ? bottom + dotsRow / 2f : tops[current] + layouts.get(current).rows() * rowH / 2f;
        }

        if (Float.isNaN(scroll) || Math.abs(target - scroll) > h * 2.5f) {
            scroll = target;
            smoothIndex = current;
        } else {
            scroll += (target - scroll) * k;
            smoothIndex += (current - smoothIndex) * k;
        }

        float centreY = y + h * 0.46f;
        for (int i = 0; i < layouts.size(); i++) {
            Layout layout = layouts.get(i);
            float shift = i > dotsAfter ? dotsRow : 0f;
            float blockTop = centreY + tops[i] + shift - scroll;
            if (blockTop > y + h + rowH) break;
            if (blockTop + layout.rows() * rowH < y - rowH) continue;

            float active = MathHelper.clamp(1f - Math.abs(i - smoothIndex), 0f, 1f) * (1f - gapOpen * 0.5f);
            float base = i < current ? 0.36f : 0.58f;
            float lineAlpha = MathHelper.lerp(active, base, 1f);
            float mid = blockTop + layout.rows() * rowH / 2f;
            float d = Math.abs(mid - (y + h / 2f)) / (h / 2f);
            float edge = 1f - smoothstep(0.6f, 1.05f, d);
            if (edge <= 0.02f) continue;

            SyncedLyrics.Line line = lyrics.lines().get(i);
            boolean karaoke = i == current && lyrics.synced() && style.highlight() != Highlight.OFF && !line.isBreak();
            drawWords(c, line, layout, timeMs, x, blockTop, w, size, rowH, style,
                    karaoke ? edge * style.alpha() : lineAlpha * edge * style.alpha(), karaoke);
        }

        if (gapOpen > 0.01f && gap >= 0f) {
            float dotsY = current < 0
                    ? centreY + (tops.length > 0 ? tops[0] : 0f) - scroll - dotsRow / 2f
                    : centreY + tops[current] + layouts.get(current).rows() * rowH - scroll + dotsRow / 2f;
            drawDots(c, style.centered() ? x + w / 2f : x + size * 1.6f, dotsY, size, gap, style, gapOpen * style.alpha());
        }

        if (!lyrics.synced()) {
            String tag = "unsynced";
            float ts = size * 0.62f;
            c.text(Fonts.REGULAR, tag, x + w - c.width(Fonts.REGULAR, tag, ts), y, ts,
                    withAlpha(style.text(), 0.3f * style.alpha()));
        }
    }

    private void layout(HudCanvas c, SyncedLyrics lyrics, float w, float size) {
        if (lyrics == laidOut && w == laidOutWidth && size == laidOutSize && c.scale() == laidOutScale && FONT == laidOutFont) return;
        laidOut = lyrics;
        laidOutFont = FONT;
        laidOutWidth = w;
        laidOutSize = size;
        laidOutScale = c.scale();
        scroll = Float.NaN;

        float rowH = size * 1.62f;
        layouts.clear();
        tops = new float[lyrics.lines().size()];
        float cursor = 0f;
        for (int i = 0; i < lyrics.lines().size(); i++) {
            Layout layout = wrap(c, lyrics.lines().get(i), size, w);
            layouts.add(layout);
            tops[i] = cursor;
            cursor += layout.rows() * rowH + size * 0.35f;
        }
    }

    public boolean drawLine(HudCanvas c, SyncedLyrics lyrics, LyricsService.Status status, long timeMs, long durationMs,
                            float x, float y, float w, float h, float size, int maxRows, Style style) {
        int current;
        boolean gap = false;
        String message = null;
        if (hasLines(lyrics)) {
            current = lyrics.indexAt(timeMs);
            gap = style.gapDots() && lyrics.synced() && lyrics.gapProgress(timeMs, MIN_GAP_MS) >= 0f;
        } else {
            message = statusText(lyrics, status);
            if (message == null || message.isEmpty() || maxRows <= 1) {
                lineLyrics = null;
                return false;
            }
            current = -2;
        }

        long now = System.nanoTime();
        if (lyrics != lineLyrics || current != lineIndex || gap != lineGap) {
            boolean sameSong = lyrics == lineLyrics && lyrics != null;
            previousIndex = sameSong ? lineIndex : -3;
            previousGap = sameSong && lineGap;
            changedAtNanos = sameSong ? now : 0L;
            lineLyrics = lyrics;
            lineIndex = current;
            lineGap = gap;
        }

        float t = changedAtNanos == 0L ? 1f : MathHelper.clamp((now - changedAtNanos) / 1e9f / SWAP_SECONDS, 0f, 1f);
        float eased = 1f - (1f - t) * (1f - t);
        float slide = size * 0.6f;

        if (eased < 1f && previousIndex != -3) {
            drawSlot(c, lyrics, previousIndex, previousGap, null, timeMs, x, y - slide * eased, w, h, size, maxRows,
                    style, (1f - eased) * 0.6f, false);
        }
        drawSlot(c, lyrics, current, gap, message, timeMs, x, y + slide * (1f - eased), w, h, size, maxRows, style,
                eased * (message != null ? 0.5f : 1f), true);
        return true;
    }

    private void drawSlot(HudCanvas c, SyncedLyrics lyrics, int index, boolean gap, String message, long timeMs,
                          float x, float y, float w, float h, float size, int maxRows, Style style, float alpha, boolean live) {
        if (alpha <= 0.01f) return;
        if (message != null) {
            drawPlain(c, message, x, y, w, h, size, maxRows, style, alpha);
            return;
        }
        if (lyrics == null || lyrics.isEmpty()) return;
        if (gap) {
            float p = live ? Math.max(0f, lyrics.gapProgress(timeMs, MIN_GAP_MS)) : 1f;
            drawDots(c, style.centered() ? x + w / 2f : x + size * 1.6f, y + h / 2f, size, p, style, alpha * style.alpha());
            return;
        }
        if (index < 0 || index >= lyrics.lines().size() || lyrics.lines().get(index).isBreak()) {
            drawPlain(c, BREAK, x, y, w, h, size, maxRows, style, alpha);
            return;
        }

        SyncedLyrics.Line line = lyrics.lines().get(index);
        float used = size;
        Layout layout = null;
        for (float s : new float[]{size, size * 0.9f, size * 0.8f}) {
            used = s;
            layout = wrap(c, line, s, w);
            if (layout.rows() <= maxRows) break;
        }
        float rowH = used * 1.45f;
        Layout page = page(layout, maxRows, timeMs, lyrics.synced());
        float top = y + (h - page.rows() * rowH) / 2f;
        boolean karaoke = live && lyrics.synced() && style.highlight() != Highlight.OFF;
        drawWords(c, line, page, timeMs, x, top, w, used, rowH, style, alpha * style.alpha(), karaoke);
    }

    private void drawPlain(HudCanvas c, String text, float x, float y, float w, float h, float size, int maxRows,
                           Style style, float alpha) {
        List<String> rows = c.wrap(FONT, text, size, w);
        if (rows.size() > maxRows) rows = rows.subList(0, maxRows);
        float rowH = size * 1.45f;
        float top = y + (h - rows.size() * rowH) / 2f;
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            float tw = c.width(FONT, row, size);
            float tx = style.centered() ? x + (w - tw) / 2f : x;
            c.text(FONT, row, tx, top + r * rowH + (rowH - size) / 2f, size, withAlpha(style.text(), alpha * style.alpha()));
        }
    }

    private static Layout wrap(HudCanvas c, SyncedLyrics.Line line, float size, float maxW) {
        List<SyncedLyrics.Word> words = line.isBreak()
                ? List.of(new SyncedLyrics.Word(line.timeMs(), line.timeMs(), BREAK))
                : SyncedLyrics.wordsOf(line);
        List<Placed> placed = new ArrayList<>(words.size());
        List<Float> rowWidths = new ArrayList<>();
        float cursor = 0f;
        int row = 0;
        for (SyncedLyrics.Word word : words) {
            float ww = c.width(FONT, word.text(), size);
            float visible = c.width(FONT, word.text().stripTrailing(), size);
            if (cursor > 0f && cursor + visible > maxW) {
                rowWidths.add(cursor);
                row++;
                cursor = 0f;
            }
            placed.add(new Placed(word, row, cursor, ww));
            cursor += ww;
        }
        rowWidths.add(cursor);
        float[] widths = new float[rowWidths.size()];
        for (int i = 0; i < widths.length; i++) widths[i] = rowWidths.get(i);
        for (Placed p : placed) {
            if (p.x() + p.width() >= widths[p.row()] - 0.01f) {
                widths[p.row()] = p.x() + c.width(FONT, p.word().text().stripTrailing(), size);
            }
        }
        return new Layout(placed, widths);
    }

    private static Layout page(Layout layout, int maxRows, long timeMs, boolean synced) {
        if (layout.rows() <= maxRows) return layout;
        int row = 0;
        if (synced) {
            for (Placed p : layout.words()) {
                if (p.word().startMs() <= timeMs) row = p.row();
            }
        }
        int first = Math.min((row / maxRows) * maxRows, layout.rows() - 1);
        int count = Math.min(maxRows, layout.rows() - first);
        List<Placed> kept = new ArrayList<>();
        for (Placed p : layout.words()) {
            if (p.row() >= first && p.row() < first + count) kept.add(new Placed(p.word(), p.row() - first, p.x(), p.width()));
        }
        float[] widths = new float[count];
        System.arraycopy(layout.rowWidths(), first, widths, 0, count);
        return new Layout(kept, widths);
    }

    private static Layout clip(Layout layout, int maxRows) {
        if (layout.rows() <= maxRows) return layout;
        List<Placed> kept = new ArrayList<>();
        for (Placed p : layout.words()) if (p.row() < maxRows) kept.add(p);
        float[] widths = new float[maxRows];
        System.arraycopy(layout.rowWidths(), 0, widths, 0, maxRows);
        return new Layout(kept, widths);
    }

    private static void drawWords(HudCanvas c, SyncedLyrics.Line line, Layout layout, long timeMs, float x, float top,
                                  float w, float size, float rowH, Style style, float alpha, boolean karaoke) {
        int unsung = withAlpha(style.text(), (karaoke ? 0.45f : 1f) * alpha);
        int sung = withAlpha(lerpColor(style.text(), style.accent() | 0xFF000000, 0.5f), alpha);
        if (style.outline()) {
            int edge = withAlpha(0xFF000000, 0.7f * alpha);
            for (Placed p : layout.words()) {
                float rowX = style.centered() ? x + (w - layout.rowWidths()[p.row()]) / 2f : x;
                c.textOutlined(FONT, p.word().text(), rowX + p.x(), top + p.row() * rowH + (rowH - size) / 2f, size,
                        karaoke ? withAlpha(style.text(), 0.3f * alpha) : unsung, Math.max(0.6f, size * 0.07f), edge);
            }
        }
        for (Placed p : layout.words()) {
            float rowX = style.centered() ? x + (w - layout.rowWidths()[p.row()]) / 2f : x;
            float wx = rowX + p.x();
            float wy = top + p.row() * rowH + (rowH - size) / 2f;
            String text = p.word().text();
            if (!karaoke) {
                c.text(FONT, text, wx, wy, size, unsung);
                continue;
            }
            SyncedLyrics.Word word = p.word();
            float progress = word.progress(timeMs);
            long since = timeMs - word.startMs();
            switch (style.highlight()) {
                case WORD -> {
                    float on = MathHelper.clamp(since / 120f, 0f, 1f);
                    c.text(FONT, text, wx, wy, size, lerpColor(unsung, sung, on));
                }
                case POP -> {
                    float on = MathHelper.clamp(since / 120f, 0f, 1f);
                    float bump = since > 0 && since < 300 ? MathHelper.sin(since / 300f * MathHelper.PI) : 0f;
                    float s = size * (1f + 0.1f * bump);
                    float lift = size * 0.2f * bump;
                    c.text(FONT, text, wx - (s - size) * 0.25f, wy - lift - (s - size) * 0.5f, s, lerpColor(unsung, sung, on));
                }
                case GLOW -> {
                    if (progress > 0f && progress < 1f) {
                        float env = MathHelper.sin(progress * MathHelper.PI);
                        c.glow(wx, wy, c.width(FONT, text.stripTrailing(), size), size, size * 0.4f, size * 0.9f,
                                withAlpha(style.accent() | 0xFF000000, 0.35f * env * alpha));
                    }
                    sweep(c, text, wx, wy, size, progress, unsung, sung);
                }
                default -> sweep(c, text, wx, wy, size, progress, unsung, sung);
            }
        }
    }

    private static void sweep(HudCanvas c, String text, float x, float y, float size, float progress, int unsung, int sung) {
        if (progress <= 0f) {
            c.text(FONT, text, x, y, size, unsung);
            return;
        }
        if (progress >= 1f) {
            c.text(FONT, text, x, y, size, sung);
            return;
        }
        String visible = text.stripTrailing();
        float filled = progress * visible.length();
        int whole = Math.min(visible.length(), (int) filled);
        float partial = filled - whole;
        String head = visible.substring(0, whole);
        c.text(FONT, text, x, y, size, unsung);
        if (!head.isEmpty()) c.text(FONT, head, x, y, size, sung);
        if (whole < visible.length() && partial > 0.02f) {
            int end = Character.isHighSurrogate(visible.charAt(whole)) && whole + 1 < visible.length() ? whole + 2 : whole + 1;
            c.text(FONT, visible.substring(whole, end), x + c.width(FONT, head, size), y, size,
                    withAlpha(sung, partial * ((sung >>> 24) / 255f)));
        }
    }

    public static float drawLineAt(HudCanvas c, SyncedLyrics.Line line, long timeMs, float cx, float top, float maxW,
                                   float size, Style style, float alpha, boolean karaoke, int maxRows) {
        Layout layout = clip(wrap(c, line, size, maxW), maxRows);
        float w = 0f;
        for (float rw : layout.rowWidths()) w = Math.max(w, rw);
        float rowH = size * 1.3f;
        Style centred = new Style(style.text(), style.accent(), style.highlight(), true, style.alpha(), style.gapDots(), style.outline());
        drawWords(c, line, layout, timeMs, cx - w / 2f, top, w, size, rowH, centred, alpha, karaoke);
        return layout.rows() * rowH;
    }

    public static void drawDotsAt(HudCanvas c, float cx, float cy, float size, float progress, Style style, float alpha) {
        drawDots(c, cx, cy, size, progress, style, alpha);
    }

    public static float width(HudCanvas c, String text, float size) {
        return c.width(FONT, text, size);
    }

    public static void put(HudCanvas c, String text, float x, float y, float size, int color, Style style, float alpha) {
        if (style.outline()) {
            c.textOutlined(FONT, text, x, y, size, color, Math.max(0.6f, size * 0.07f), withAlpha(0xFF000000, 0.7f * alpha));
        } else {
            c.text(FONT, text, x, y, size, color);
        }
    }

    private static void drawDots(HudCanvas c, float cx, float cy, float size, float progress, Style style, float alpha) {
        if (alpha <= 0.01f) return;
        float r = size * 0.22f;
        float spacing = size * 0.75f;
        float breathe = 1f + 0.12f * MathHelper.sin((System.nanoTime() / 1e9f) * 3.4f);
        float out = progress > 0.92f ? 1f - (progress - 0.92f) / 0.08f : 1f;
        for (int i = 0; i < 3; i++) {
            float fill = MathHelper.clamp(progress * 3f - i, 0f, 1f);
            float rr = r * breathe * (0.8f + 0.2f * fill) * out;
            float dx = cx + (i - 1) * spacing;
            int col = lerpColor(withAlpha(style.text(), 0.3f * alpha), withAlpha(style.accent() | 0xFF000000, alpha), fill);
            c.rect(dx - rr, cy - rr, rr * 2f, rr * 2f, col, rr);
        }
    }

    private static float smoothstep(float edge0, float edge1, float v) {
        float t = MathHelper.clamp((v - edge0) / (edge1 - edge0), 0f, 1f);
        return t * t * (3f - 2f * t);
    }
}
