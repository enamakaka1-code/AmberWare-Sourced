package amberware.util.sounds.media;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

public final class LyricsService {
    public enum Status { IDLE, LOADING, FOUND, NOT_FOUND, ERROR }

    private static final String API = "https://lrclib.net/api/search";
    private static final String NETEASE_SEARCH = "https://music.163.com/api/search/get?type=1&limit=10&s=";
    private static final String NETEASE_LYRIC = "https://music.163.com/api/song/lyric/v1?lv=-1&yv=-1&tv=-1&id=";
    private static final String BROWSER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";
    private static final long NETEASE_MAX_DURATION_DIFF_MS = 2500L;
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern SPEED_TAG = Pattern.compile(
            "(?i)\\s*[(\\[][^)\\]]*\\b(slowed|sped|speed|nightcore|daycore|reverb)\\b[^)\\]]*[)\\]]");
    private static final Pattern SPEED_SUFFIX = Pattern.compile(
            "(?i)\\s+[-–—|]\\s+.*\\b(slowed|sped|speed|nightcore|daycore|reverb)\\b.*$");
    private static final Pattern SLOWER = Pattern.compile("(?i)\\b(slowed|daycore)\\b");
    private static final Pattern FASTER = Pattern.compile("(?i)\\b(sped|speed\\s*up|nightcore)\\b");
    private static final Pattern VARIANT = Pattern.compile("(?i)\\b(live|remix|cover|instrumental|karaoke|sped|slowed|acoustic|demo)\\b");

    public static volatile boolean wordSync = true;
    private static final String USER_AGENT = "AmberWare Minecraft client (lyrics HUD)";
    private static final double MAX_DURATION_DIFF_S = 8.0;

    private static final Pattern DECORATION_PARENS = Pattern.compile(
            "\\s*[(\\[][^)\\]]*(feat\\.?|ft\\.|with |remaster|version|edit|mix|live|mono|stereo|deluxe|explicit)[^)\\]]*[)\\]]",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DECORATION_SUFFIX = Pattern.compile(
            "\\s+-\\s+.*(remaster|version|edit|mix|live|mono|stereo|deluxe).*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ARTIST_SPLIT = Pattern.compile("\\s*(,|&| feat\\.?| ft\\.| x | and )\\s*",
            Pattern.CASE_INSENSITIVE);

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AmberWare-Lyrics");
        t.setDaemon(true);
        return t;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final Map<String, SyncedLyrics> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, SyncedLyrics> eldest) {
            return size() > 64;
        }
    };

    private static final long RETRY_AFTER_MS = 10_000L;
    private static final int MAX_ATTEMPTS = 3;
    private static final long SETTLE_MS = 600L;
    private static final long STALE_LENGTH_SETTLE_MS = 4_500L;

    private static volatile String currentKey = "";
    private static volatile SyncedLyrics current;
    private static volatile Status status = Status.IDLE;
    private static volatile long failedAt;
    private static int attempts;
    private static String currentTitle = "", currentArtist = "";
    private static long currentDuration, changedAt, settleMs;
    private static boolean started;
    private static final ThreadLocal<String> WORKING_FOR = new ThreadLocal<>();

    private LyricsService() {
    }

    public static synchronized void request(String title, String artist, long durationMs) {
        if (title == null || title.isBlank()) {
            currentKey = "";
            current = null;
            status = Status.IDLE;
            return;
        }
        String safeArtist = artist == null ? "" : artist;
        String key = title + '\u0000' + safeArtist + '\u0000' + Math.round(durationMs / 1000.0) + (wordSync ? "\u0000w" : "");
        long now = System.currentTimeMillis();
        if (!key.equals(currentKey)) {
            boolean newSong = !title.equals(currentTitle) || !safeArtist.equals(currentArtist);
            settleMs = newSong && durationMs > 0 && Math.abs(durationMs - currentDuration) < 1000L
                    ? STALE_LENGTH_SETTLE_MS : SETTLE_MS;
            currentKey = key;
            currentTitle = title;
            currentArtist = safeArtist;
            currentDuration = durationMs;
            changedAt = now;
            attempts = 0;
            started = false;
            synchronized (CACHE) {
                if (CACHE.containsKey(key)) {
                    current = CACHE.get(key);
                    status = current == null ? Status.NOT_FOUND : Status.FOUND;
                    started = true;
                    return;
                }
            }
            current = null;
            status = Status.LOADING;
            return;
        }
        if (!started) {
            if (now - changedAt < settleMs) return;
            started = true;
            fetch(key, title, safeArtist, durationMs);
            return;
        }
        if (status == Status.ERROR && attempts < MAX_ATTEMPTS && now - failedAt > RETRY_AFTER_MS) {
            fetch(key, title, safeArtist, durationMs);
        }
    }

    private static void fetch(String key, String title, String artist, long durationMs) {
        attempts++;
        status = Status.LOADING;
        EXECUTOR.execute(() -> {
            if (!key.equals(currentKey)) return;
            WORKING_FOR.set(key);
            try {
                SyncedLyrics found = lookup(title, artist, durationMs);
                synchronized (CACHE) {
                    CACHE.put(key, found);
                }
                if (key.equals(currentKey)) {
                    current = found;
                    status = found == null ? Status.NOT_FOUND : Status.FOUND;
                }
            } catch (CancellationException e) {
            } catch (Exception e) {
                if (key.equals(currentKey)) {
                    failedAt = System.currentTimeMillis();
                    status = Status.ERROR;
                }
            } finally {
                WORKING_FOR.remove();
            }
        });
    }

    public static SyncedLyrics current() {
        return current;
    }

    public static Status status() {
        return status;
    }

    private static SyncedLyrics lookup(String title, String artist, long durationMs) throws Exception {
        SyncedLyrics exact = lookupExact(title, artist, durationMs);
        if (exact != null && !exact.isEmpty()) return exact;
        String original = speedBase(title);
        if (original != null && durationMs > 0) {
            SyncedLyrics stretched = lookupStretched(title, original, artist, durationMs);
            if (stretched != null) return stretched;
        }
        return exact;
    }

    static String speedBase(String title) {
        String t = SPEED_TAG.matcher(title).replaceAll("");
        t = SPEED_SUFFIX.matcher(t).replaceAll("").trim();
        return t.isEmpty() || t.equalsIgnoreCase(title.trim()) ? null : t;
    }

    private static SyncedLyrics lookupStretched(String title, String original, String artist, long durationMs) throws Exception {
        double min = 0.55, max = 1.8;
        if (SLOWER.matcher(title).find()) min = 1.03;
        else if (FASTER.matcher(title).find()) max = 0.97;
        String cleanOriginal = clean(original);
        String firstArtist = artist.isBlank() ? "" : ARTIST_SPLIT.split(artist, 2)[0].trim();
        for (String who : firstArtist.isEmpty() ? new String[]{""} : new String[]{firstArtist, ""}) {
            if (wordSync) {
                try {
                    SyncedLyrics words = netEaseAnyLength(cleanOriginal, who, durationMs, min, max);
                    if (words != null) return words;
                } catch (CancellationException e) {
                    throw e;
                } catch (Exception ignored) {
                }
            }
            String query = who.isEmpty() ? "q=" + enc(cleanOriginal) : "track_name=" + enc(cleanOriginal) + "&artist_name=" + enc(who);
            JsonObject best = null;
            double bestScore = Double.MAX_VALUE;
            for (JsonElement el : search(query)) {
                if (!el.isJsonObject()) continue;
                JsonObject c = el.getAsJsonObject();
                String synced = string(c, "syncedLyrics");
                JsonElement d = c.get("duration");
                if (synced == null || synced.isBlank() || d == null || d.isJsonNull() || d.getAsDouble() <= 0) continue;
                String name = string(c, "trackName");
                if (name == null || !norm(clean(name)).equals(norm(cleanOriginal))) continue;
                double ratio = durationMs / (d.getAsDouble() * 1000.0);
                if (ratio < min || ratio > max) continue;
                double score = Math.abs(ratio - (min > 1 ? 1.2 : max < 1 ? 0.83 : 1.0));
                if (score < bestScore) {
                    bestScore = score;
                    best = c;
                }
            }
            if (best != null) {
                SyncedLyrics parsed = SyncedLyrics.parseLrc(string(best, "syncedLyrics"));
                if (!parsed.isEmpty()) return parsed.scaled(durationMs / (best.get("duration").getAsDouble() * 1000.0));
            }
        }
        return null;
    }

    private static SyncedLyrics netEaseAnyLength(String title, String artist, long durationMs, double min, double max) throws Exception {
        JsonObject root = JsonParser.parseString(get(NETEASE_SEARCH + enc((title + " " + artist).trim()))).getAsJsonObject();
        JsonObject result = root.has("result") && root.get("result").isJsonObject() ? root.getAsJsonObject("result") : null;
        if (result == null || !result.has("songs")) return null;
        String want = norm(title);
        String wantArtist = norm(artist);
        java.util.List<double[]> candidates = new java.util.ArrayList<>();
        for (JsonElement el : result.getAsJsonArray("songs")) {
            JsonObject song = el.getAsJsonObject();
            String name = string(song, "name");
            if (name == null || VARIANT.matcher(name).find() || !norm(clean(name)).equals(want) || !song.has("duration")) continue;
            if (!wantArtist.isEmpty()) {
                boolean match = false;
                if (song.has("artists")) {
                    for (JsonElement a : song.getAsJsonArray("artists")) {
                        String an = norm(string(a.getAsJsonObject(), "name"));
                        if (!an.isEmpty() && (an.contains(wantArtist) || wantArtist.contains(an))) match = true;
                    }
                }
                if (!match) continue;
            }
            double theirs = song.get("duration").getAsDouble();
            if (theirs <= 0) continue;
            double ratio = durationMs / theirs;
            if (ratio < min || ratio > max) continue;
            candidates.add(new double[]{song.get("id").getAsLong(), ratio});
        }
        for (int i = 0; i < Math.min(3, candidates.size()); i++) {
            JsonObject lyric = JsonParser.parseString(get(NETEASE_LYRIC + (long) candidates.get(i)[0])).getAsJsonObject();
            String yrc = nested(lyric, "yrc");
            if (yrc != null && !yrc.isBlank()) {
                SyncedLyrics parsed = SyncedLyrics.parseYrc(yrc);
                if (parsed.lines().size() >= 3) return parsed.scaled(candidates.get(i)[1]);
            }
        }
        return null;
    }

    private static SyncedLyrics lookupExact(String title, String artist, long durationMs) throws Exception {
        String cleanTitle = clean(title);
        String firstArtist = artist.isBlank() ? "" : ARTIST_SPLIT.split(artist, 2)[0].trim();

        SyncedLyrics netEaseWords = null, netEaseLines = null;
        if (wordSync) {
            try {
                SyncedLyrics[] found = netEase(title, cleanTitle, firstArtist, durationMs);
                if (found != null) {
                    netEaseWords = found[0];
                    netEaseLines = found[1];
                }
            } catch (CancellationException e) {
                throw e;
            } catch (Exception ignored) {
            }
        }

        JsonObject best;
        try {
            best = pick(search("track_name=" + enc(title) + "&artist_name=" + enc(artist)), durationMs);
            if (best == null && (!cleanTitle.equals(title) || !firstArtist.equals(artist))) {
                best = pick(search("track_name=" + enc(cleanTitle) + "&artist_name=" + enc(firstArtist)), durationMs);
            }
            if (best == null) {
                best = pick(search("q=" + enc((firstArtist + " " + cleanTitle).trim())), durationMs);
            }
        } catch (CancellationException e) {
            throw e;
        } catch (Exception e) {
            if (netEaseWords != null) return netEaseWords;
            throw e;
        }
        SyncedLyrics lrclib = null;
        if (best != null && !bool(best, "instrumental")) {
            String synced = string(best, "syncedLyrics");
            if (synced != null && !synced.isBlank()) lrclib = SyncedLyrics.parseLrc(synced);
        }
        if (netEaseWords != null) {
            return lrclib != null && !lrclib.isEmpty() ? netEaseWords.alignedTo(lrclib) : netEaseWords;
        }
        if (best == null) return netEaseLines;

        if (bool(best, "instrumental")) return SyncedLyrics.INSTRUMENTAL;
        if (lrclib != null && !lrclib.isEmpty()) return lrclib;
        if (netEaseLines != null) return netEaseLines;
        String plain = string(best, "plainLyrics");
        if (plain != null && !plain.isBlank()) {
            SyncedLyrics estimated = SyncedLyrics.estimate(plain, durationMs);
            if (!estimated.isEmpty()) return estimated;
        }
        return null;
    }

    private static SyncedLyrics[] netEase(String title, String cleanTitle, String firstArtist, long durationMs) throws Exception {
        String query = (cleanTitle + " " + firstArtist).trim();
        JsonObject root = JsonParser.parseString(get(NETEASE_SEARCH + enc(query))).getAsJsonObject();
        JsonObject result = root.has("result") && root.get("result").isJsonObject() ? root.getAsJsonObject("result") : null;
        if (result == null || !result.has("songs")) return null;

        String wantTitle = norm(cleanTitle);
        String wantArtist = norm(firstArtist);
        boolean wantVariant = VARIANT.matcher(title).find();
        java.util.List<long[]> candidates = new java.util.ArrayList<>();
        for (JsonElement el : result.getAsJsonArray("songs")) {
            JsonObject song = el.getAsJsonObject();
            String name = string(song, "name");
            if (name == null) continue;
            if (!wantVariant && VARIANT.matcher(name).find()) continue;
            String gotTitle = norm(clean(name));
            if (gotTitle.isEmpty() || !(gotTitle.equals(wantTitle) || gotTitle.startsWith(wantTitle) || wantTitle.startsWith(gotTitle))) continue;
            boolean artistMatch = wantArtist.isEmpty();
            if (song.has("artists")) {
                for (JsonElement a : song.getAsJsonArray("artists")) {
                    String an = norm(string(a.getAsJsonObject(), "name"));
                    if (!an.isEmpty() && (an.equals(wantArtist) || an.contains(wantArtist) || wantArtist.contains(an))) artistMatch = true;
                }
            }
            if (!artistMatch) continue;
            long diff = durationMs > 0 && song.has("duration") ? Math.abs(song.get("duration").getAsLong() - durationMs) : 0L;
            if (diff > NETEASE_MAX_DURATION_DIFF_MS) continue;
            candidates.add(new long[]{song.get("id").getAsLong(), diff});
        }
        if (candidates.isEmpty()) return null;
        candidates.sort((x, y) -> Long.compare(x[1], y[1]));

        SyncedLyrics lines = null;
        for (int i = 0; i < Math.min(3, candidates.size()); i++) {
            JsonObject lyric = JsonParser.parseString(get(NETEASE_LYRIC + candidates.get(i)[0])).getAsJsonObject();
            String yrc = nested(lyric, "yrc");
            if (yrc != null && !yrc.isBlank()) {
                SyncedLyrics parsed = SyncedLyrics.parseYrc(yrc);
                if (parsed.lines().size() >= 3) return new SyncedLyrics[]{parsed, null};
            }
            String lrc = nested(lyric, "lrc");
            if (lines == null && lrc != null && !lrc.isBlank()) {
                StringBuilder plainLrc = new StringBuilder();
                for (String line : lrc.split("\\r?\\n")) {
                    if (!line.trim().startsWith("{")) plainLrc.append(line).append('\n');
                }
                SyncedLyrics parsed = SyncedLyrics.parseLrc(plainLrc.toString());
                if (parsed.lines().size() >= 3) lines = parsed;
            }
        }
        return new SyncedLyrics[]{null, lines};
    }

    private static String nested(JsonObject object, String field) {
        JsonElement e = object.get(field);
        if (e == null || !e.isJsonObject()) return null;
        return string(e.getAsJsonObject(), "lyric");
    }

    private static void stillWanted() {
        String key = WORKING_FOR.get();
        if (key != null && !key.equals(currentKey)) throw new CancellationException();
    }

    private static String get(String url) throws Exception {
        stillWanted();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", BROWSER_AGENT)
                .header("Accept", "application/json")
                .header("Referer", "https://music.163.com/")
                .GET()
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) throw new IllegalStateException("HTTP " + response.statusCode());
        return response.body();
    }

    private static String norm(String value) {
        return value == null ? "" : NON_WORD.matcher(value.toLowerCase()).replaceAll("");
    }

    private static JsonArray search(String query) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(API + "?" + query))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .GET()
                .build();
        for (int attempt = 0; ; attempt++) {
            stillWanted();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int code = response.statusCode();
            if (code == 404) return new JsonArray();
            if (code == 200) {
                JsonElement root = JsonParser.parseString(response.body());
                return root.isJsonArray() ? root.getAsJsonArray() : new JsonArray();
            }
            boolean busy = code == 429 || code >= 500;
            if (!busy || attempt >= 2) throw new IllegalStateException("LRCLIB HTTP " + code);
            Thread.sleep(attempt == 0 ? 700L : 1800L);
        }
    }

    private static JsonObject pick(JsonArray results, long durationMs) {
        JsonObject best = null;
        double bestScore = Double.MAX_VALUE;
        double ours = durationMs / 1000.0;
        for (JsonElement element : results) {
            if (!element.isJsonObject()) continue;
            JsonObject candidate = element.getAsJsonObject();
            boolean instrumental = bool(candidate, "instrumental");
            String synced = string(candidate, "syncedLyrics");
            String plain = string(candidate, "plainLyrics");
            boolean hasSynced = synced != null && !synced.isBlank();
            boolean hasPlain = plain != null && !plain.isBlank();
            if (!instrumental && !hasSynced && !hasPlain) continue;

            double diff = 0.0;
            JsonElement duration = candidate.get("duration");
            if (durationMs > 0 && duration != null && !duration.isJsonNull()) {
                diff = Math.abs(duration.getAsDouble() - ours);
                if (diff > MAX_DURATION_DIFF_S) continue;
            }
            double score = diff + (hasSynced ? 0.0 : 100.0) + (instrumental ? 50.0 : 0.0);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private static String clean(String title) {
        String t = DECORATION_PARENS.matcher(title).replaceAll("");
        t = DECORATION_SUFFIX.matcher(t).replaceAll("").trim();
        return t.isEmpty() ? title : t;
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String string(JsonObject object, String field) {
        JsonElement e = object.get(field);
        return e == null || e.isJsonNull() ? null : e.getAsString();
    }

    private static boolean bool(JsonObject object, String field) {
        JsonElement e = object.get(field);
        return e != null && !e.isJsonNull() && e.getAsBoolean();
    }
}
