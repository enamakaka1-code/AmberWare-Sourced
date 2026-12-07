package amberware.license;

import amberware.Initialization;
import amberware.modules.module.ModuleStructure;
import amberware.util.string.chat.ChatMessage;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;

public final class License {
    private static final String DEFAULT_API = "https://amberware-auth.amberware-auth.workers.dev";
    private static final Duration RECHECK = Duration.ofMinutes(20);
    private static final int CLIENT_ITERATIONS = 120_000;

    private static final boolean LOGIN_REQUIRED = false;

    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    private static volatile boolean active;
    private static volatile String message = "Checking your AmberWare account…";
    private static volatile String username = "";
    private static volatile String uid = "";
    private static boolean watching;

    private License() {}

    public static boolean isActive() {
        return active;
    }

    public static String message() {
        return message;
    }

    public static String username() {
        return username;
    }

    public static String uid() {
        return uid;
    }

    public static void check() {
        boolean dev = FabricLoader.getInstance().isDevelopmentEnvironment() && !Boolean.getBoolean("amberware.forceLicense");
        if (dev || !LOGIN_REQUIRED) {
            active = true;
            username = dev ? "developer" : "user";
            message = "";
            return;
        }
        Result result = verify();
        apply(result);
        startWatching();
    }

    private record Result(boolean active, boolean definite, String message, String username, String uid) {}

    private static Result verify() {
        String token = token();
        if (token == null) {
            return new Result(false, true, "Log in with your AmberWare account below.", "", "");
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(api() + "/api/me"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + token.trim())
                    .header("X-HWID", Hwid.get())
                    .header("User-Agent", "AmberWare")
                    .GET().build();
            HttpResponse<String> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
            JsonObject body = JsonParser.parseString(res.body()).getAsJsonObject();
            if (res.statusCode() / 100 != 2) {
                if (token.equals(readSavedToken())) forgetSavedToken();
                return new Result(false, true, body.get("message").getAsString() + " Log in again.", "", "");
            }
            JsonObject user = body.getAsJsonObject("user");
            boolean ok = user.get("active").getAsBoolean();
            return new Result(ok, true,
                    ok ? "" : "Your AmberWare plan has expired. Redeem a key to keep using AmberWare.",
                    user.get("username").getAsString(), user.get("uid").getAsString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {}
        return new Result(false, false, "Couldn't reach the AmberWare servers. Check your internet connection.", "", "");
    }

    private static void apply(Result result) {
        active = result.active();
        message = result.message();
        if (result.active()) {
            username = result.username();
            uid = result.uid();
        }
    }

    public static void recheck(Runnable done) {
        Thread t = new Thread(() -> {
            apply(verify());
            MinecraftClient.getInstance().execute(done);
        }, "AmberWare-License");
        t.setDaemon(true);
        t.start();
    }

    private static synchronized void startWatching() {
        if (watching) return;
        watching = true;
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(RECHECK.toMillis());
                } catch (InterruptedException e) {
                    return;
                }
                Result result = verify();
                if (!result.definite()) continue;
                boolean wasActive = active;
                apply(result);
                if (wasActive && !result.active()) MinecraftClient.getInstance().execute(License::revoked);
            }
        }, "AmberWare-License");
        t.setDaemon(true);
        t.start();
    }

    private static void revoked() {
        try {
            for (ModuleStructure module : Initialization.getInstance().getManager().getModuleProvider().getModuleStructures()) {
                if (module.isState()) module.setState(false);
            }
        } catch (Exception ignored) {}
        if (MinecraftClient.getInstance().player != null) ChatMessage.brandmessage(message);
    }

    public static String login(String user, String password) {
        try {
            JsonObject body = new JsonObject();
            body.addProperty("username", user);
            body.addProperty("password", passwordHash(user, password));
            body.addProperty("hwid", Hwid.get());
            HttpRequest req = HttpRequest.newBuilder(URI.create(api() + "/api/login"))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .header("X-HWID", Hwid.get())
                    .header("User-Agent", "AmberWare")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
            HttpResponse<String> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
            JsonObject answer = JsonParser.parseString(res.body()).getAsJsonObject();
            if (res.statusCode() / 100 != 2) {
                return answer.has("message") ? answer.get("message").getAsString() : "Login failed (" + res.statusCode() + ").";
            }
            Path file = sessionFile();
            Files.createDirectories(file.getParent());
            JsonObject saved = new JsonObject();
            saved.addProperty("token", answer.get("token").getAsString());
            Files.writeString(file, saved.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "Interrupted.";
        } catch (java.io.IOException e) {
            return "Couldn't reach the AmberWare servers. Check your internet connection.";
        } catch (Exception e) {
            return "Unexpected answer from the AmberWare servers.";
        }
        apply(verify());
        return active ? null : message;
    }

    private static String token() {
        String env = System.getenv("AMBERWARE_SESSION");
        if (env != null && !env.isBlank()) return env.trim();
        String saved = readSavedToken();
        if (saved != null) return saved;
        return readToken(launcherSettings(), "amberToken");
    }

    private static void forgetSavedToken() {
        try {
            Files.deleteIfExists(sessionFile());
        } catch (Exception ignored) {}
    }

    private static String readSavedToken() {
        return readToken(sessionFile(), "token");
    }

    private static String readToken(Path file, String key) {
        try {
            if (!Files.isRegularFile(file)) return null;
            JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (!o.has(key) || o.get(key).isJsonNull()) return null;
            String token = o.get(key).getAsString().trim();
            return token.isEmpty() ? null : token;
        } catch (Exception e) {
            return null;
        }
    }

    private static Path sessionFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("amberware").resolve("session.json");
    }

    private static Path launcherSettings() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String home = System.getProperty("user.home");
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            return Path.of(appData != null ? appData : home, ".amberware", "launcher.json");
        }
        if (os.contains("mac")) return Path.of(home, "Library", "Application Support", "AmberWare", "launcher.json");
        return Path.of(home, ".amberware", "launcher.json");
    }

    private static String passwordHash(String user, String password) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(),
                ("amberware|" + user.toLowerCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8), CLIENT_ITERATIONS, 256);
        return HexFormat.of().formatHex(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded());
    }

    private static String api() {
        String prop = System.getProperty("amberware.api");
        if (prop != null && !prop.isBlank()) return prop.trim().replaceAll("/+$", "");
        String env = System.getenv("AMBERWARE_API");
        if (env != null && !env.isBlank()) return env.trim().replaceAll("/+$", "");
        return DEFAULT_API;
    }
}
