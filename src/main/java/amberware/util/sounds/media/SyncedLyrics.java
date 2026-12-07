package amberware.util.sounds.media;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record SyncedLyrics(List<Line> lines, boolean synced, boolean instrumental, boolean wordSynced) {
    public record Word(long startMs, long endMs, String text) {
        public float progress(long ms) {
            if (ms <= startMs) return 0f;
            if (ms >= endMs) return 1f;
            return (ms - startMs) / (float) Math.max(1L, endMs - startMs);
        }
    }

    public record Line(long timeMs, String text, long endMs, List<Word> words) {
        public Line(long timeMs, String text) {
            this(timeMs, text, -1L, List.of());
        }

        public boolean isBreak() {
            return text.isEmpty();
        }

        public float progress(long ms) {
            if (words.isEmpty() || endMs <= timeMs) return ms >= timeMs ? 1f : 0f;
            if (ms <= timeMs) return 0f;
            if (ms >= endMs) return 1f;
            return (ms - timeMs) / (float) (endMs - timeMs);
        }
    }

    public static final SyncedLyrics INSTRUMENTAL = new SyncedLyrics(List.of(), true, true, false);

    private static final Pattern TIME_TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");
    private static final Pattern WORD_TAG = Pattern.compile("<(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?>");
    private static final Pattern OFFSET_TAG = Pattern.compile("\\[offset:\\s*([+-]?\\d+)\\s*]", Pattern.CASE_INSENSITIVE);
    private static final Pattern YRC_LINE = Pattern.compile("^\\[(\\d+),(\\d+)](.*)$");
    private static final Pattern YRC_WORD = Pattern.compile("\\((\\d+),(\\d+),-?\\d+\\)");

    private static final float DEFAULT_RATE = 270f;

    public SyncedLyrics(List<Line> lines, boolean synced, boolean instrumental) {
        this(lines, synced, instrumental, false);
    }

    public boolean isEmpty() {
        return lines.isEmpty();
    }

    public int indexAt(long ms) {
        int lo = 0, hi = lines.size() - 1, found = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).timeMs() <= ms) {
                found = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return found;
    }

    public long nextTime(int index, long fallback) {
        return index + 1 < lines.size() ? lines.get(index + 1).timeMs() : fallback;
    }

    public float gapProgress(long ms, long minGapMs) {
        int index = indexAt(ms);
        long gapStart;
        if (index < 0) {
            gapStart = 0L;
        } else {
            Line line = lines.get(index);
            gapStart = line.isBreak() ? line.timeMs() : Math.max(line.timeMs(), line.endMs());
            if (ms < gapStart) return -1f;
        }
        long next = nextTime(index, -1L);
        if (next < 0 || next - gapStart < minGapMs) return -1f;
        return Math.min(1f, (ms - gapStart) / (float) (next - gapStart));
    }

    public SyncedLyrics alignedTo(SyncedLyrics reference) {
        List<Long> diffs = new ArrayList<>();
        int from = 0;
        for (Line line : lines) {
            String key = key(line.text());
            if (key.length() < 4) continue;
            for (int j = from; j < reference.lines().size(); j++) {
                if (key(reference.lines().get(j).text()).equals(key)) {
                    diffs.add(reference.lines().get(j).timeMs() - line.timeMs());
                    from = j + 1;
                    break;
                }
            }
        }
        if (diffs.size() < 3) return this;
        diffs.sort(Long::compare);
        long shift = diffs.get(diffs.size() / 2);
        if (Math.abs(shift) < 400L || Math.abs(shift) > 15_000L) return this;
        List<Line> out = new ArrayList<>(lines.size());
        for (Line line : lines) {
            List<Word> words = new ArrayList<>(line.words().size());
            for (Word w : line.words()) words.add(new Word(Math.max(0L, w.startMs() + shift), Math.max(0L, w.endMs() + shift), w.text()));
            out.add(new Line(Math.max(0L, line.timeMs() + shift), line.text(), Math.max(0L, line.endMs() + shift), List.copyOf(words)));
        }
        return new SyncedLyrics(List.copyOf(out), synced, instrumental, wordSynced);
    }

    public SyncedLyrics scaled(double ratio) {
        if (Math.abs(ratio - 1.0) < 0.005) return this;
        List<Line> out = new ArrayList<>(lines.size());
        for (Line line : lines) {
            List<Word> words = new ArrayList<>(line.words().size());
            for (Word w : line.words()) words.add(new Word(Math.round(w.startMs() * ratio), Math.round(w.endMs() * ratio), w.text()));
            out.add(new Line(Math.round(line.timeMs() * ratio), line.text(), Math.round(line.endMs() * ratio), List.copyOf(words)));
        }
        return new SyncedLyrics(List.copyOf(out), synced, instrumental, wordSynced);
    }

    private static String key(String text) {
        return text.toLowerCase().replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    public static SyncedLyrics parseLrc(String lrc) {
        long offset = 0L;
        Matcher offsetMatcher = OFFSET_TAG.matcher(lrc);
        if (offsetMatcher.find()) {
            try {
                offset = Long.parseLong(offsetMatcher.group(1));
            } catch (NumberFormatException ignored) {
            }
        }

        List<Line> lines = new ArrayList<>();
        boolean anyWordTags = false;
        for (String raw : lrc.split("\\r?\\n")) {
            Matcher m = TIME_TAG.matcher(raw);
            List<Long> times = new ArrayList<>();
            int textStart = 0;
            while (m.find() && m.start() == textStart) {
                times.add(Math.max(0L, time(m.group(1), m.group(2), m.group(3)) - offset));
                textStart = m.end();
            }
            if (times.isEmpty()) continue;
            String body = raw.substring(textStart);
            List<Word> words = List.of();
            if (WORD_TAG.matcher(body).find()) {
                words = enhancedWords(body, offset);
                anyWordTags = !words.isEmpty();
            }
            String text = WORD_TAG.matcher(body).replaceAll("").replaceAll("\\s+", " ").trim();
            for (long t : times) lines.add(new Line(t, text, -1L, words));
        }
        lines.sort((a, b) -> Long.compare(a.timeMs(), b.timeMs()));
        while (!lines.isEmpty() && lines.get(0).isBreak()) lines.remove(0);
        return timed(lines, true, anyWordTags);
    }

    public static SyncedLyrics parseYrc(String yrc) {
        List<Line> lines = new ArrayList<>();
        for (String raw : yrc.split("\\r?\\n")) {
            Matcher m = YRC_LINE.matcher(raw.trim());
            if (!m.matches()) continue;
            long start = Long.parseLong(m.group(1));
            long length = Long.parseLong(m.group(2));
            String body = m.group(3);
            List<Word> words = new ArrayList<>();
            Matcher w = YRC_WORD.matcher(body);
            int textStart = -1;
            long ws = 0, wl = 0;
            while (w.find()) {
                if (textStart >= 0) addWord(words, ws, ws + wl, body.substring(textStart, w.start()));
                ws = Long.parseLong(w.group(1));
                wl = Long.parseLong(w.group(2));
                textStart = w.end();
            }
            if (textStart >= 0) addWord(words, ws, ws + wl, body.substring(textStart));
            if (words.isEmpty()) continue;
            StringBuilder text = new StringBuilder();
            for (Word word : words) text.append(word.text());
            String lineText = text.toString().trim();
            if (isCredit(lineText, start, lines.size())) continue;
            lines.add(new Line(start, lineText, start + length, List.copyOf(words)));
        }
        lines.sort((a, b) -> Long.compare(a.timeMs(), b.timeMs()));
        return timed(lines, true, true);
    }

    private static final Pattern CREDIT = Pattern.compile(
            "(作词|作曲|编曲|制作|监制|混音|母带|和声|吉他|贝斯|演唱|原唱|翻唱|词：|曲：|Lyrics by|Composed by|Produced by)");

    private static boolean isCredit(String text, long start, int index) {
        if (CREDIT.matcher(text).find()) return true;
        return index < 2 && start < 3000L && text.contains(" - ");
    }

    public static SyncedLyrics estimate(String plain, long durationMs) {
        List<String> texts = new ArrayList<>();
        for (String raw : plain.split("\\r?\\n")) {
            String text = raw.trim();
            if (!text.isEmpty()) texts.add(text);
        }
        if (texts.isEmpty()) return new SyncedLyrics(List.of(), false, false, false);

        long span = Math.max(30_000L, durationMs);
        long start = (long) (span * 0.06);
        long usable = (long) (span * 0.88);
        List<Line> lines = new ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            lines.add(new Line(start + usable * i / texts.size(), texts.get(i)));
        }
        SyncedLyrics timed = timed(lines, false, false);
        return new SyncedLyrics(timed.lines(), false, false, false);
    }

    private static SyncedLyrics timed(List<Line> lines, boolean synced, boolean wordSynced) {
        float rate = singingRate(lines);
        List<Line> out = new ArrayList<>(lines.size());
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            long next = i + 1 < lines.size() ? lines.get(i + 1).timeMs() : -1L;
            if (line.isBreak()) {
                out.add(new Line(line.timeMs(), line.text(), line.timeMs(), List.of()));
                continue;
            }
            if (!line.words().isEmpty()) {
                long end = line.endMs() > line.timeMs() ? line.endMs() : line.words().get(line.words().size() - 1).endMs();
                out.add(new Line(line.timeMs(), line.text(), end, fillWordEnds(line.words(), end)));
                continue;
            }
            out.add(estimateLine(line, next, rate));
        }
        return new SyncedLyrics(List.copyOf(out), synced, false, wordSynced);
    }

    private static float singingRate(List<Line> lines) {
        List<Float> samples = new ArrayList<>();
        for (int i = 0; i + 1 < lines.size(); i++) {
            Line line = lines.get(i);
            if (line.isBreak()) continue;
            int syllables = syllables(line.text());
            long gap = lines.get(i + 1).timeMs() - line.timeMs();
            if (syllables < 3 || gap <= 300 || gap > 9000) continue;
            samples.add(gap / (float) syllables);
        }
        if (samples.isEmpty()) return DEFAULT_RATE;
        samples.sort(Float::compare);
        float median = samples.get(samples.size() / 2) * 0.86f;
        return Math.max(140f, Math.min(480f, median));
    }

    private static Line estimateLine(Line line, long next, float rate) {
        String[] tokens = tokens(line.text()).toArray(new String[0]);
        int total = 0;
        float[] weights = new float[tokens.length];
        float weightSum = 0f;
        for (int i = 0; i < tokens.length; i++) {
            int s = syllables(tokens[i]);
            total += s;
            float w = s + 0.35f;
            String bare = tokens[i].strip();
            char last = bare.isEmpty() ? ' ' : bare.charAt(bare.length() - 1);
            if (last == ',' || last == ';' || last == ':') w += 0.6f;
            if (last == '.' || last == '!' || last == '?') w += 0.8f;
            if (i == tokens.length - 1) w *= 1.45f;
            weights[i] = w;
            weightSum += w;
        }
        long start = line.timeMs();
        long natural = (long) (total * rate * 1.1f + 220f);
        long available = next > start ? next - start - 70L : natural;
        long sung;
        if (available <= natural * 1.7f) {
            sung = (long) (available * 0.95f);
        } else {
            sung = Math.max(Math.min(available, 350L), Math.min(available, natural));
        }
        sung = Math.max(1L, sung);
        long end = start + Math.max(1L, sung);

        List<Word> words = new ArrayList<>(tokens.length);
        float cursor = 0f;
        for (int i = 0; i < tokens.length; i++) {
            long ws = start + (long) (sung * cursor / weightSum);
            cursor += weights[i];
            long we = start + (long) (sung * cursor / weightSum);
            words.add(new Word(ws, Math.max(ws + 1, we), tokens[i]));
        }
        return new Line(start, line.text(), end, List.copyOf(words));
    }

    private static List<Word> fillWordEnds(List<Word> words, long lineEnd) {
        boolean complete = true;
        for (Word w : words) complete &= w.endMs() > w.startMs();
        if (complete) return words;
        List<Word> out = new ArrayList<>(words.size());
        for (int i = 0; i < words.size(); i++) {
            Word w = words.get(i);
            long end = i + 1 < words.size() ? words.get(i + 1).startMs() : Math.max(lineEnd, w.startMs() + 400L);
            out.add(new Word(w.startMs(), Math.max(w.startMs() + 1, end), w.text()));
        }
        return List.copyOf(out);
    }

    private static List<Word> enhancedWords(String body, long offset) {
        List<Word> words = new ArrayList<>();
        Matcher m = WORD_TAG.matcher(body);
        int textStart = -1;
        long start = 0L;
        while (m.find()) {
            if (textStart >= 0) addWord(words, start, -1L, body.substring(textStart, m.start()));
            start = Math.max(0L, time(m.group(1), m.group(2), m.group(3)) - offset);
            textStart = m.end();
        }
        if (textStart >= 0) addWord(words, start, -1L, body.substring(textStart));
        return words;
    }

    private static void addWord(List<Word> words, long start, long end, String text) {
        if (text.isEmpty()) return;
        if (text.isBlank()) {
            if (!words.isEmpty()) {
                Word last = words.remove(words.size() - 1);
                words.add(new Word(last.startMs(), last.endMs(), last.text() + " "));
            }
            return;
        }
        words.add(new Word(start, end, text));
    }

    private static long time(String minutes, String seconds, String fraction) {
        long ms = Long.parseLong(minutes) * 60_000L + Long.parseLong(seconds) * 1000L;
        if (fraction != null) ms += Long.parseLong(fraction) * (fraction.length() == 1 ? 100L : fraction.length() == 2 ? 10L : 1L);
        return ms;
    }

    static int syllables(String text) {
        int count = 0;
        boolean inVowel = false;
        int letters = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = Character.toLowerCase(text.charAt(i));
            Character.UnicodeScript script = Character.UnicodeScript.of(c);
            if (script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
                    || script == Character.UnicodeScript.KATAKANA || script == Character.UnicodeScript.HANGUL) {
                count++;
                inVowel = false;
                continue;
            }
            if (!Character.isLetter(c)) {
                inVowel = false;
                continue;
            }
            letters++;
            boolean vowel = "aeiouyàáâäèéêëìíîïòóôöùúûüæøåœ".indexOf(c) >= 0;
            if (vowel && !inVowel) count++;
            inVowel = vowel;
        }
        String lower = text.toLowerCase().replaceAll("[^a-z]", "");
        if (count > 1 && lower.endsWith("e") && !lower.endsWith("le")) count--;
        if (count == 0 && letters > 0) count = 1;
        return count;
    }

    public static List<Word> wordsOf(Line line) {
        if (!line.words().isEmpty()) return line.words();
        List<String> tokens = tokens(line.text());
        List<Word> words = new ArrayList<>(tokens.size());
        for (String token : tokens) words.add(new Word(line.timeMs(), line.timeMs(), token));
        return words;
    }

    public static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        String[] parts = text.trim().split("\\s+");
        for (int p = 0; p < parts.length; p++) {
            if (parts[p].isEmpty()) continue;
            List<String> pieces = new ArrayList<>();
            StringBuilder run = new StringBuilder();
            for (int cp : parts[p].codePoints().toArray()) {
                if (isCjk(cp)) {
                    if (run.length() > 0) {
                        pieces.add(run.toString());
                        run.setLength(0);
                    }
                    pieces.add(new String(Character.toChars(cp)));
                } else if (!Character.isLetterOrDigit(cp) && run.length() == 0 && !pieces.isEmpty()) {
                    int last = pieces.size() - 1;
                    pieces.set(last, pieces.get(last) + new String(Character.toChars(cp)));
                } else {
                    run.appendCodePoint(cp);
                }
            }
            if (run.length() > 0) pieces.add(run.toString());
            if (pieces.isEmpty()) continue;
            if (p < parts.length - 1) pieces.set(pieces.size() - 1, pieces.get(pieces.size() - 1) + " ");
            out.addAll(pieces);
        }
        return out;
    }

    public static boolean isCjk(int cp) {
        Character.UnicodeScript s = Character.UnicodeScript.of(cp);
        return s == Character.UnicodeScript.HAN || s == Character.UnicodeScript.HIRAGANA || s == Character.UnicodeScript.KATAKANA;
    }

    public static boolean isCjkWord(String word) {
        String t = word.strip();
        if (t.isEmpty()) return false;
        return isCjk(t.codePointAt(0));
    }

    @Override
    public String toString() {
        return "SyncedLyrics" + Arrays.asList(lines.size(), synced, instrumental, wordSynced);
    }
}
