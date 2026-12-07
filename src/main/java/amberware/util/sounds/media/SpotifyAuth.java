package amberware.util.sounds.media;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.awt.Desktop;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Timer;
import java.util.TimerTask;

public class SpotifyAuth {
    public static String CLIENT_ID = credential("SPOTIFY_CLIENT_ID", "clientId");
    public static String CLIENT_SECRET = credential("SPOTIFY_CLIENT_SECRET", "clientSecret");

    private static String credential(String env, String key) {
        String value = System.getenv(env);
        if (value != null && !value.isBlank()) return value.trim();
        java.nio.file.Path file = java.nio.file.Path.of("AmberWare", "spotify.properties");
        if (java.nio.file.Files.isRegularFile(file)) {
            try (java.io.InputStream in = java.nio.file.Files.newInputStream(file)) {
                java.util.Properties props = new java.util.Properties();
                props.load(in);
                return props.getProperty(key, "").trim();
            } catch (java.io.IOException ignored) {
            }
        }
        return "";
    }

    private static final String REDIRECT_URI = "http://127.0.0.1:8080/callback";

    private static HttpServer server;
    private static String refreshToken;
    private static Timer refreshTimer;

    public static void startAuth() {
        System.out.println("Starting Spotify Auth Flow...");
        if (CLIENT_ID.isBlank() || CLIENT_SECRET.isBlank()) {
            System.out.println("Set clientId and clientSecret in AmberWare/spotify.properties");
            return;
        }

        try {
            if (server != null) {
                server.stop(0);
            }

            server = HttpServer.create(new InetSocketAddress(8080), 0);
            server.createContext("/callback", new HttpHandler() {
                @Override
                public void handle(HttpExchange exchange) {
                    try {
                        String query = exchange.getRequestURI().getQuery();
                        if (query != null && query.startsWith("code=")) {
                            String code = query.substring(5);

                            String response = "<html><body style='font-family:sans-serif;text-align:center;margin-top:20%;'><h1>Spotify Connected Successfully!</h1><p>You can close this tab and return to Minecraft.</p></body></html>";
                            exchange.sendResponseHeaders(200, response.length());
                            OutputStream os = exchange.getResponseBody();
                            os.write(response.getBytes());
                            os.close();

                            exchangeCodeForToken(code);

                            new Thread(() -> server.stop(0)).start();
                        } else {
                            String response = "Auth failed.";
                            exchange.sendResponseHeaders(400, response.length());
                            exchange.getResponseBody().write(response.getBytes());
                            exchange.close();
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            });
            server.setExecutor(null);
            server.start();

            String authUrl = "https://accounts.spotify.com/authorize?client_id=" + CLIENT_ID
                    + "&response_type=code&redirect_uri=" + REDIRECT_URI
                    + "&scope=user-read-currently-playing";

            try {
                net.minecraft.util.Util.getOperatingSystem().open(new URI(authUrl));
            } catch (Exception e) {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(new URI(authUrl));
                }
            }
            System.out.println("IF BROWSER DID NOT OPEN, GO HERE: " + authUrl);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void exchangeCodeForToken(String code) {
        try {
            URL url = new URL("https://accounts.spotify.com/api/token");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);

            String auth = CLIENT_ID + ":" + CLIENT_SECRET;
            String encodedAuth = Base64.getEncoder().encodeToString(auth.getBytes(StandardCharsets.UTF_8));
            conn.setRequestProperty("Authorization", "Basic " + encodedAuth);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");

            String body = "grant_type=authorization_code&code=" + code + "&redirect_uri=" + REDIRECT_URI;
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }

            if (conn.getResponseCode() == 200) {
                String json = readResponse(conn);
                parseTokens(json);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void refreshAccessToken() {
        if (refreshToken == null) return;

        try {
            URL url = new URL("https://accounts.spotify.com/api/token");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);

            String auth = CLIENT_ID + ":" + CLIENT_SECRET;
            String encodedAuth = Base64.getEncoder().encodeToString(auth.getBytes(StandardCharsets.UTF_8));
            conn.setRequestProperty("Authorization", "Basic " + encodedAuth);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");

            String body = "grant_type=refresh_token&refresh_token=" + refreshToken;
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }

            if (conn.getResponseCode() == 200) {
                String json = readResponse(conn);
                parseTokens(json);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void parseTokens(String json) {
        String accessToken = extractJsonString(json, "\"access_token\":\"", "\"");
        if (accessToken != null) {
            ExternalMediaPoller.setSpotifyToken(accessToken);
        }

        String newRefreshToken = extractJsonString(json, "\"refresh_token\":\"", "\"");
        if (newRefreshToken != null) {
            refreshToken = newRefreshToken;
        }

        String expiresInStr = extractJsonNumber(json, "\"expires_in\":");
        if (expiresInStr != null && refreshTimer == null) {
            int expiresInSeconds = Integer.parseInt(expiresInStr);
            int refreshDelayMs = (expiresInSeconds - 300) * 1000;
            if (refreshDelayMs > 0) {
                refreshTimer = new Timer(true);
                refreshTimer.schedule(new TimerTask() {
                    @Override
                    public void run() {
                        refreshAccessToken();
                    }
                }, refreshDelayMs, refreshDelayMs);
            }
        }
    }

    private static String readResponse(HttpURLConnection conn) throws Exception {
        BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
        String inputLine;
        StringBuilder response = new StringBuilder();
        while ((inputLine = in.readLine()) != null) {
            response.append(inputLine);
        }
        in.close();
        return response.toString();
    }

    private static String extractJsonString(String json, String startKey, String endMarker) {
        int startIdx = json.indexOf(startKey);
        if (startIdx == -1) return null;
        startIdx += startKey.length();
        int endIdx = json.indexOf(endMarker, startIdx);
        if (endIdx == -1) return null;
        return json.substring(startIdx, endIdx);
    }

    private static String extractJsonNumber(String json, String startKey) {
        int startIdx = json.indexOf(startKey);
        if (startIdx == -1) return null;
        startIdx += startKey.length();
        int endIdx = startIdx;
        while (endIdx < json.length() && Character.isDigit(json.charAt(endIdx))) {
            endIdx++;
        }
        if (endIdx == startIdx) return null;
        return json.substring(startIdx, endIdx);
    }

    private static String appToken = null;
    private static long appTokenExpires = 0;

    public static String getAppToken() {
        if (appToken != null && System.currentTimeMillis() < appTokenExpires) {
            return appToken;
        }

        try {
            java.net.URL url = new java.net.URL("https://accounts.spotify.com/api/token");
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();

            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");

            String body = "grant_type=client_credentials&client_id=" + CLIENT_ID + "&client_secret=" + CLIENT_SECRET;
            byte[] out = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);

            try (java.io.OutputStream os = conn.getOutputStream()) {
                os.write(out);
            }

            if (conn.getResponseCode() == 200) {
                java.io.InputStream in = conn.getInputStream();
                String response = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);

                int tokenIdx = response.indexOf("\"access_token\"");
                if (tokenIdx != -1) {
                    int colonIdx = response.indexOf(":", tokenIdx);
                    int startQuote = response.indexOf("\"", colonIdx);
                    int endQuote = response.indexOf("\"", startQuote + 1);
                    appToken = response.substring(startQuote + 1, endQuote);
                    appTokenExpires = System.currentTimeMillis() + (3500 * 1000);
                    return appToken;
                }
            } else {
                System.err.println("Spotify App Token Error: HTTP " + conn.getResponseCode());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }
}
