package amberware.screens.account;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class SkinChanger {
    public record Cape(String id, String alias, boolean active) {}

    public record Profile(String name, String skinUrl, boolean slim, List<Cape> capes) {
        public Cape activeCape() {
            for (Cape cape : capes) if (cape.active()) return cape;
            return null;
        }
    }

    public static final class SkinException extends RuntimeException {
        public SkinException(String message) {
            super(message);
        }
    }

    private static final String PROFILE = "https://api.minecraftservices.com/minecraft/profile";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private SkinChanger() {}

    public static CompletableFuture<Profile> profile(String token) {
        return async(() -> parseProfile(send(authed(token, PROFILE).GET().build())));
    }

    public static CompletableFuture<Profile> upload(String token, Path file, boolean slim) {
        return async(() -> {
            byte[] png = readSkin(file);
            String boundary = "AmberWare" + UUID.randomUUID().toString().replace("-", "");
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            String head = "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"variant\"\r\n\r\n"
                    + (slim ? "slim" : "classic") + "\r\n"
                    + "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\n"
                    + "Content-Type: image/png\r\n\r\n";
            body.writeBytes(head.getBytes(StandardCharsets.UTF_8));
            body.writeBytes(png);
            body.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            HttpRequest request = authed(token, PROFILE + "/skins")
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                    .build();
            return parseProfile(send(request));
        });
    }

    public static CompletableFuture<Profile> fromUrl(String token, String url, boolean slim) {
        return async(() -> setUrl(token, url, slim));
    }

    public static CompletableFuture<Profile> copyPlayer(String token, String playerName) {
        return async(() -> {
            String[] skin = lookupSkin(playerName);
            return setUrl(token, skin[0], Boolean.parseBoolean(skin[1]));
        });
    }

    public static CompletableFuture<Profile> reset(String token) {
        return async(() -> parseProfile(send(authed(token, PROFILE + "/skins/active").DELETE().build())));
    }

    public static CompletableFuture<Profile> equipCape(String token, String capeId) {
        return async(() -> {
            HttpRequest request;
            if (capeId == null) {
                request = authed(token, PROFILE + "/capes/active").DELETE().build();
            } else {
                JsonObject json = new JsonObject();
                json.addProperty("capeId", capeId);
                request = authed(token, PROFILE + "/capes/active")
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString(json.toString()))
                        .build();
            }
            return parseProfile(send(request));
        });
    }

    public static CompletableFuture<byte[]> download(String url) {
        return async(() -> {
            HttpResponse<byte[]> response = HTTP.send(HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) throw new SkinException("Couldn't download the skin");
            return response.body();
        });
    }

    private interface Task<T> {
        T run() throws Exception;
    }

    private static <T> CompletableFuture<T> async(Task<T> task) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return task.run();
            } catch (SkinException e) {
                throw e;
            } catch (java.net.http.HttpTimeoutException e) {
                throw new SkinException("Mojang didn't answer in time, try again");
            } catch (java.io.IOException e) {
                throw new SkinException("Network error: " + e.getMessage());
            } catch (Exception e) {
                throw new SkinException("Failed: " + e.getMessage());
            }
        });
    }

    public static String message(Throwable t) {
        while (t instanceof CompletionException && t.getCause() != null) t = t.getCause();
        return t.getMessage() == null ? "Something went wrong" : t.getMessage();
    }

    private static Profile setUrl(String token, String url, boolean slim) throws Exception {
        if (!url.startsWith("http://") && !url.startsWith("https://")) throw new SkinException("That isn't a link");
        if (url.startsWith("http://textures.minecraft.net/")) url = "https://" + url.substring("http://".length());
        JsonObject json = new JsonObject();
        json.addProperty("variant", slim ? "slim" : "classic");
        json.addProperty("url", url);
        HttpRequest request = authed(token, PROFILE + "/skins")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.toString()))
                .build();
        return parseProfile(send(request));
    }

    private static HttpRequest.Builder authed(String token, String url) {
        if (token == null || token.isBlank()) throw new SkinException("Sign in with Microsoft first");
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json");
    }

    private static String send(HttpRequest request) throws Exception {
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        int code = response.statusCode();
        if (code >= 200 && code < 300) return response.body();
        throw new SkinException(switch (code) {
            case 401 -> "Microsoft sign-in expired, press Microsoft to sign in again";
            case 403 -> "This account isn't allowed to change skins";
            case 404 -> "This account doesn't own Minecraft";
            case 429 -> "Too many changes, wait a minute and try again";
            default -> {
                String detail = errorMessage(response.body());
                yield detail != null ? detail : "Mojang returned error " + code;
            }
        });
    }

    private static String errorMessage(String body) {
        try {
            JsonObject json = JsonParser.parseString(body).getAsJsonObject();
            for (String key : new String[]{"errorMessage", "error", "details"}) {
                if (json.has(key) && json.get(key).isJsonPrimitive()) return json.get(key).getAsString();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static Profile parseProfile(String body) {
        JsonObject json = JsonParser.parseString(body).getAsJsonObject();
        String name = json.has("name") ? json.get("name").getAsString() : "";
        String skinUrl = null;
        boolean slim = false;
        if (json.has("skins")) {
            for (JsonElement el : json.getAsJsonArray("skins")) {
                JsonObject skin = el.getAsJsonObject();
                if (!"ACTIVE".equalsIgnoreCase(str(skin, "state"))) continue;
                skinUrl = str(skin, "url");
                slim = "SLIM".equalsIgnoreCase(str(skin, "variant"));
            }
        }
        List<Cape> capes = new ArrayList<>();
        if (json.has("capes")) {
            JsonArray array = json.getAsJsonArray("capes");
            for (JsonElement el : array) {
                JsonObject cape = el.getAsJsonObject();
                capes.add(new Cape(str(cape, "id"), str(cape, "alias"), "ACTIVE".equalsIgnoreCase(str(cape, "state"))));
            }
        }
        return new Profile(name, skinUrl, slim, capes);
    }

    private static String str(JsonObject json, String key) {
        return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : "";
    }

    private static String[] lookupSkin(String playerName) throws Exception {
        HttpResponse<String> idResponse = HTTP.send(HttpRequest.newBuilder(
                        URI.create("https://api.mojang.com/users/profiles/minecraft/" + playerName))
                .timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (idResponse.statusCode() != 200) throw new SkinException("No player called " + playerName);
        String id = JsonParser.parseString(idResponse.body()).getAsJsonObject().get("id").getAsString();

        HttpResponse<String> profile = HTTP.send(HttpRequest.newBuilder(
                        URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + id))
                .timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (profile.statusCode() != 200) throw new SkinException("Couldn't load " + playerName + "'s skin");
        for (JsonElement el : JsonParser.parseString(profile.body()).getAsJsonObject().getAsJsonArray("properties")) {
            JsonObject prop = el.getAsJsonObject();
            if (!"textures".equals(str(prop, "name"))) continue;
            String decoded = new String(Base64.getDecoder().decode(str(prop, "value")), StandardCharsets.UTF_8);
            JsonObject textures = JsonParser.parseString(decoded).getAsJsonObject().getAsJsonObject("textures");
            if (textures == null || !textures.has("SKIN")) break;
            JsonObject skin = textures.getAsJsonObject("SKIN");
            boolean slim = skin.has("metadata") && "slim".equals(str(skin.getAsJsonObject("metadata"), "model"));
            return new String[]{str(skin, "url"), String.valueOf(slim)};
        }
        throw new SkinException(playerName + " uses a default skin");
    }

    private static byte[] readSkin(Path file) throws Exception {
        if (!Files.isRegularFile(file)) throw new SkinException("File not found");
        byte[] bytes = Files.readAllBytes(file);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        if (image == null) throw new SkinException("That isn't an image");
        if (image.getWidth() != 64 || (image.getHeight() != 64 && image.getHeight() != 32)) {
            throw new SkinException("Skins must be 64x64 or 64x32, this is " + image.getWidth() + "x" + image.getHeight());
        }
        if (!file.getFileName().toString().toLowerCase().endsWith(".png")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            bytes = out.toByteArray();
        }
        return bytes;
    }
}
