package cc.monolith.AtlasClient.spotify;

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
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

public final class CoverArtLookup {
    @FunctionalInterface
    public interface Loader {
        byte[] load(String url) throws Exception;
    }

    public record Candidate(String source, String title, String artist, String album, List<String> urls, double score) {
    }

    public record Result(byte[] bytes, Candidate candidate) {
    }

    private static final String USER_AGENT = "AmberWare/1.0 (Minecraft client music HUD)";
    private static final double PERFECT = 2.0;

    private static final Pattern BRACKETS = Pattern.compile("\\s*[(\\[{][^)\\]}]*[)\\]}]");
    private static final Pattern DASH_SUFFIX = Pattern.compile("\\s+[-–—]\\s+.*$");
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern ARTIST_SEPARATORS = Pattern.compile(
            "\\s*(?:,|;|/|&|\\+|\\bfeat\\.?|\\bft\\.?|\\bfeaturing\\b|\\bwith\\b|\\bx\\b|\\band\\b|\\bvs\\.?)\\s*",
            Pattern.CASE_INSENSITIVE);
    private static final String[] OTHER_VERSIONS = {
            "remix", "live", "acoustic", "karaoke", "instrumental", "cover", "tribute", "slowed", "sped up",
            "nightcore", "8-bit", "8 bit", "lullaby", "piano version", "made famous", "in the style of", "reverb"
    };
    private static final String[] COMPILATION_WORDS = {
            "greatest hits", "best of", "collection", "essentials", "now that's", "hits 20", "workout", "party mix",
            "top 100", "anthems"
    };
    private static final String[] MARKETS = {"JP", "GB", "DE", "KR", "BR", "FR"};

    private final HttpClient http;
    private final Loader loader;

    public CoverArtLookup(HttpClient http, Loader loader) {
        this.http = http;
        this.loader = loader;
    }

    public Result find(String title, String artist, String album, BooleanSupplier stillWanted) {
        if (title == null || title.isBlank()) return null;
        String ourArtist = artist == null ? "" : artist;
        String ourAlbum = album == null ? "" : album;
        List<String> artists = splitArtists(ourArtist);
        String mainArtist = artists.isEmpty() ? "" : artists.get(0);
        String simpleTitle = simplify(title);

        LinkedHashSet<String> terms = new LinkedHashSet<>();
        terms.add((mainArtist + " " + simpleTitle).trim());
        terms.add((ourArtist + " " + title).trim());
        if (!ourAlbum.isBlank()) terms.add((mainArtist + " " + simplify(ourAlbum)).trim());

        Scorer scorer = new Scorer(title, ourArtist, ourAlbum);
        List<Candidate> pool = new ArrayList<>();
        String first = terms.iterator().next();

        for (String term : terms) {
            if (!stillWanted.getAsBoolean()) return null;
            pool.addAll(deezer(term, scorer));
            if (best(pool) >= PERFECT) break;
            pool.addAll(itunes(term, "", scorer));
            if (best(pool) >= PERFECT) break;
        }
        for (String market : MARKETS) {
            if (best(pool) >= PERFECT || !stillWanted.getAsBoolean()) break;
            pool.addAll(itunes(first, market, scorer));
        }
        if (best(pool) < PERFECT && stillWanted.getAsBoolean()) pool.addAll(bandcamp(first, scorer));
        if (best(pool) < PERFECT && stillWanted.getAsBoolean()) pool.addAll(audius(first, scorer));
        if (best(pool) < PERFECT && stillWanted.getAsBoolean()) pool.addAll(musicBrainz(simpleTitle, mainArtist, scorer));

        pool.removeIf(c -> c.score() <= 0.0);
        pool.sort(Comparator.comparingDouble(Candidate::score).reversed());

        Set<String> tried = new HashSet<>();
        for (Candidate candidate : pool) {
            for (String url : candidate.urls()) {
                if (url == null || url.isBlank() || !tried.add(url)) continue;
                if (!stillWanted.getAsBoolean()) return null;
                try {
                    byte[] bytes = loader.load(url);
                    if (bytes != null && bytes.length > 0) return new Result(bytes, candidate);
                } catch (Exception ignored) {
                }
            }
        }
        return null;
    }

    private static double best(List<Candidate> pool) {
        double best = 0.0;
        for (Candidate c : pool) best = Math.max(best, c.score());
        return best;
    }

    private List<Candidate> deezer(String term, Scorer scorer) {
        List<Candidate> out = new ArrayList<>();
        JsonObject root = getJson("https://api.deezer.com/search/track?limit=10&q=" + enc(term));
        for (JsonElement e : array(root, "data")) {
            JsonObject t = e.getAsJsonObject();
            JsonObject artist = object(t, "artist");
            JsonObject album = object(t, "album");
            if (album == null) continue;
            out.add(scorer.candidate("deezer", str(t, "title"), artist == null ? "" : str(artist, "name"),
                    str(album, "title"), List.of(str(album, "cover_xl"), str(album, "cover_big"), str(album, "cover_medium")),
                    0.06));
        }
        return out;
    }

    private List<Candidate> itunes(String term, String market, Scorer scorer) {
        List<Candidate> out = new ArrayList<>();
        String country = market.isEmpty() ? "" : "&country=" + market;
        JsonObject root = getJson("https://itunes.apple.com/search?media=music&entity=song&limit=10" + country
                + "&term=" + enc(term));
        for (JsonElement e : array(root, "results")) {
            JsonObject t = e.getAsJsonObject();
            String art = str(t, "artworkUrl100");
            if (art.isBlank()) continue;
            out.add(scorer.candidate("itunes" + (market.isEmpty() ? "" : "-" + market), str(t, "trackName"),
                    str(t, "artistName"), str(t, "collectionName"),
                    List.of(resizeItunes(art, "1200x1200bb"), resizeItunes(art, "600x600bb"), art), 0.05));
        }
        return out;
    }

    private List<Candidate> bandcamp(String term, Scorer scorer) {
        List<Candidate> out = new ArrayList<>();
        JsonObject body = new JsonObject();
        body.addProperty("search_text", term);
        body.addProperty("search_filter", "t");
        body.addProperty("full_page", false);
        body.add("fan_id", null);
        JsonObject root = postJson("https://bandcamp.com/api/bcsearch_public_api/1/autocomplete_elastic", body.toString());
        JsonObject auto = root == null ? null : object(root, "auto");
        for (JsonElement e : array(auto, "results")) {
            JsonObject t = e.getAsJsonObject();
            String img = str(t, "img");
            if (img.isBlank()) continue;
            out.add(scorer.candidate("bandcamp", str(t, "name"), str(t, "band_name"), str(t, "album_name"),
                    List.of(img.replaceAll("_\\d+\\.jpg$", "_10.jpg"), img), 0.03));
        }
        return out;
    }

    private List<Candidate> audius(String term, Scorer scorer) {
        List<Candidate> out = new ArrayList<>();
        JsonObject root = getJson("https://discoveryprovider.audius.co/v1/tracks/search?limit=8&app_name=AmberWare&query="
                + enc(term));
        for (JsonElement e : array(root, "data")) {
            JsonObject t = e.getAsJsonObject();
            JsonObject user = object(t, "user");
            JsonObject artwork = object(t, "artwork");
            if (artwork == null) continue;
            out.add(scorer.candidate("audius", str(t, "title"), user == null ? "" : str(user, "name"), "",
                    List.of(str(artwork, "1000x1000"), str(artwork, "480x480")), 0.0));
        }
        return out;
    }

    private List<Candidate> musicBrainz(String title, String artist, Scorer scorer) {
        List<Candidate> out = new ArrayList<>();
        if (title.isBlank() || artist.isBlank()) return out;
        String query = "recording:\"" + mbEscape(title) + "\" AND artist:\"" + mbEscape(artist) + "\"";
        JsonObject root = getJson("https://musicbrainz.org/ws/2/recording/?fmt=json&limit=8&query=" + enc(query));
        for (JsonElement e : array(root, "recordings")) {
            JsonObject r = e.getAsJsonObject();
            StringBuilder credit = new StringBuilder();
            for (JsonElement a : array(r, "artist-credit")) {
                JsonObject ac = a.getAsJsonObject();
                credit.append(str(ac, "name")).append(str(ac, "joinphrase").isEmpty() ? ", " : str(ac, "joinphrase"));
            }
            List<String> urls = new ArrayList<>();
            String albumName = "";
            for (JsonElement rel : array(r, "releases")) {
                JsonObject release = rel.getAsJsonObject();
                if (albumName.isEmpty()) albumName = str(release, "title");
                urls.add("https://coverartarchive.org/release/" + str(release, "id") + "/front-500");
                if (urls.size() >= 4) break;
            }
            if (urls.isEmpty()) continue;
            out.add(scorer.candidate("musicbrainz", str(r, "title"), credit.toString(), albumName, urls, 0.04));
        }
        return out;
    }

    private static final class Scorer {
        private final String rawTitle;
        private final String titleKey;
        private final String simpleTitleKey;
        private final List<String> artistKeys;
        private final String albumKey;

        Scorer(String title, String artist, String album) {
            this.rawTitle = title.toLowerCase(Locale.ROOT);
            this.titleKey = key(title);
            this.simpleTitleKey = key(simplify(title));
            this.artistKeys = artistKeys(artist);
            this.albumKey = key(album);
        }

        Candidate candidate(String source, String title, String artist, String album, List<String> urls, double bonus) {
            return new Candidate(source, title, artist, album, urls, score(title, artist, album, bonus));
        }

        private double score(String title, String artist, String album, double bonus) {
            if (title.isBlank() || artist.isBlank()) return 0.0;
            double titleScore = Math.max(similarity(titleKey, key(title)), similarity(simpleTitleKey, key(simplify(title))));
            if (titleScore < 0.7) return 0.0;

            boolean artistMatch = false;
            for (String theirs : artistKeys(artist)) {
                if (artistKeys.contains(theirs)) {
                    artistMatch = true;
                    break;
                }
            }
            if (!artistMatch) return 0.0;

            String candidateText = (title + " " + album).toLowerCase(Locale.ROOT);
            double penalty = 0.0;
            for (String word : OTHER_VERSIONS) {
                if (candidateText.contains(word) && !rawTitle.contains(word)) {
                    penalty += 0.6;
                    break;
                }
            }
            String albumLower = album.toLowerCase(Locale.ROOT);
            for (String word : COMPILATION_WORDS) {
                if (albumLower.contains(word)) {
                    penalty += 0.15;
                    break;
                }
            }
            double albumBonus = !albumKey.isEmpty() && similarity(albumKey, key(album)) >= 0.85 ? 0.3 : 0.0;
            return titleScore + 1.0 + bonus + albumBonus - penalty;
        }
    }

    private static double similarity(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        if (a.equals(b)) return 1.0;
        Set<String> ta = new HashSet<>(Arrays.asList(a.split(" ")));
        Set<String> tb = new HashSet<>(Arrays.asList(b.split(" ")));
        Set<String> union = new HashSet<>(ta);
        union.addAll(tb);
        Set<String> common = new HashSet<>(ta);
        common.retainAll(tb);
        double jaccard = union.isEmpty() ? 0.0 : (double) common.size() / union.size();
        if (jaccard >= 0.75) return 0.85;
        if (jaccard >= 0.5) return 0.7;
        if (ta.size() == 1 && tb.size() == 1 && Math.min(a.length(), b.length()) >= 2 && (a.contains(b) || b.contains(a))) {
            return 0.7;
        }
        return 0.0;
    }

    static String key(String value) {
        if (value == null) return "";
        String n = Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        String stripped = DASH_SUFFIX.matcher(BRACKETS.matcher(n).replaceAll(" ")).replaceAll("");
        String k = NON_WORD.matcher(stripped).replaceAll(" ").trim();
        return k.isEmpty() ? NON_WORD.matcher(n).replaceAll(" ").trim() : k;
    }

    static String simplify(String title) {
        String t = DASH_SUFFIX.matcher(BRACKETS.matcher(title).replaceAll("")).replaceAll("").trim();
        return t.isEmpty() ? title.trim() : t;
    }

    static List<String> splitArtists(String artist) {
        List<String> out = new ArrayList<>();
        if (artist == null) return out;
        for (String part : ARTIST_SEPARATORS.split(artist)) {
            String p = part.trim();
            if (!p.isEmpty()) out.add(p);
        }
        return out;
    }

    private static List<String> artistKeys(String artist) {
        List<String> keys = new ArrayList<>();
        for (String a : splitArtists(artist)) {
            String k = key(a);
            if (k.startsWith("the ")) k = k.substring(4);
            if (!k.isEmpty()) keys.add(k);
        }
        String whole = key(artist);
        if (whole.startsWith("the ")) whole = whole.substring(4);
        if (!whole.isEmpty() && !keys.contains(whole)) keys.add(whole);
        return keys;
    }

    private JsonObject getJson(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(6))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            return parse(http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return null;
        }
    }

    private JsonObject postJson(String url, String body) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(6))
                    .header("User-Agent", USER_AGENT)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            return parse(http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return null;
        }
    }

    private static JsonObject parse(HttpResponse<String> response) {
        if (response.statusCode() < 200 || response.statusCode() >= 300 || response.body() == null) return null;
        JsonElement root = JsonParser.parseString(response.body());
        return root.isJsonObject() ? root.getAsJsonObject() : null;
    }

    private static JsonArray array(JsonObject object, String field) {
        if (object == null) return new JsonArray();
        JsonElement e = object.get(field);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
    }

    private static JsonObject object(JsonObject object, String field) {
        JsonElement e = object.get(field);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static String str(JsonObject object, String field) {
        JsonElement e = object.get(field);
        return e == null || e.isJsonNull() || !e.isJsonPrimitive() ? "" : e.getAsString();
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String mbEscape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String resizeItunes(String url, String size) {
        return url.replaceAll("\\d+x\\d+(bb|-\\d+)?\\.(jpg|png)$", size + ".jpg");
    }
}
