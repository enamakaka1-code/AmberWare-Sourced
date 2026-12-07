package amberware.util.session;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.session.Session;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public class MicrosoftAuthenticator {
    private static final String CLIENT_ID = "54fd49e4-2103-4044-9603-2b028c814ec3";
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    public static void login(Consumer<String> statusCallback, Consumer<Session> successCallback) {
        CompletableFuture.runAsync(() -> {
            try {
                statusCallback.accept("Starting Microsoft Login...");
                HttpRequest deviceCodeRequest = HttpRequest.newBuilder()
                        .uri(URI.create("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString("client_id=" + CLIENT_ID + "&scope=XboxLive.signin offline_access"))
                        .build();

                HttpResponse<String> deviceCodeResponse = HTTP_CLIENT.send(deviceCodeRequest, HttpResponse.BodyHandlers.ofString());
                JsonObject deviceCodeJson = JsonParser.parseString(deviceCodeResponse.body()).getAsJsonObject();

                String userCode = deviceCodeJson.get("user_code").getAsString();
                String deviceCode = deviceCodeJson.get("device_code").getAsString();
                String verificationUri = deviceCodeJson.get("verification_uri").getAsString();
                int interval = deviceCodeJson.get("interval").getAsInt();

                statusCallback.accept("Wait... " + userCode);
                try {
                    net.minecraft.client.MinecraftClient.getInstance().keyboard.setClipboard(userCode);
                    net.minecraft.util.Util.getOperatingSystem().open(new java.net.URI(verificationUri));
                } catch (Exception ignored) {
                }

                String accessToken = null;
                while (accessToken == null) {
                    Thread.sleep(interval * 1000L);
                    HttpRequest tokenRequest = HttpRequest.newBuilder()
                            .uri(URI.create("https://login.microsoftonline.com/consumers/oauth2/v2.0/token"))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString("client_id=" + CLIENT_ID +
                                    "&grant_type=urn:ietf:params:oauth:grant-type:device_code" +
                                    "&device_code=" + deviceCode))
                            .build();

                    HttpResponse<String> tokenResponse = HTTP_CLIENT.send(tokenRequest, HttpResponse.BodyHandlers.ofString());
                    JsonObject tokenJson = JsonParser.parseString(tokenResponse.body()).getAsJsonObject();

                    if (tokenJson.has("access_token")) {
                        accessToken = tokenJson.get("access_token").getAsString();
                    } else if (tokenJson.has("error")) {
                        String error = tokenJson.get("error").getAsString();
                        if ("authorization_declined".equals(error) || "expired_token".equals(error) || "bad_verification_code".equals(error)) {
                            statusCallback.accept("Login failed or expired.");
                            return;
                        }
                    }
                }

                statusCallback.accept("Authenticating with Xbox...");
                JsonObject xblReqParams = new JsonObject();
                xblReqParams.addProperty("SiteName", "user.auth.xboxlive.com");
                xblReqParams.addProperty("RelyingParty", "http://auth.xboxlive.com");
                xblReqParams.addProperty("TokenType", "JWT");
                JsonObject xblReqProperties = new JsonObject();
                xblReqProperties.addProperty("AuthMethod", "RPS");
                xblReqProperties.addProperty("SiteName", "user.auth.xboxlive.com");
                xblReqProperties.addProperty("RpsTicket", "d=" + accessToken);
                xblReqParams.add("Properties", xblReqProperties);

                HttpRequest xblRequest = HttpRequest.newBuilder()
                        .uri(URI.create("https://user.auth.xboxlive.com/user/authenticate"))
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(xblReqParams.toString()))
                        .build();

                HttpResponse<String> xblResponse = HTTP_CLIENT.send(xblRequest, HttpResponse.BodyHandlers.ofString());
                JsonObject xblJson = JsonParser.parseString(xblResponse.body()).getAsJsonObject();
                String xblToken = xblJson.get("Token").getAsString();
                String xblUhs = xblJson.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();

                statusCallback.accept("Authenticating with XSTS...");
                JsonObject xstsReqParams = new JsonObject();
                xstsReqParams.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
                xstsReqParams.addProperty("TokenType", "JWT");
                JsonObject xstsReqProperties = new JsonObject();
                xstsReqProperties.addProperty("SandboxId", "RETAIL");
                JsonArray userTokens = new JsonArray();
                userTokens.add(xblToken);
                xstsReqProperties.add("UserTokens", userTokens);
                xstsReqParams.add("Properties", xstsReqProperties);

                HttpRequest xstsRequest = HttpRequest.newBuilder()
                        .uri(URI.create("https://xsts.auth.xboxlive.com/xsts/authorize"))
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(xstsReqParams.toString()))
                        .build();

                HttpResponse<String> xstsResponse = HTTP_CLIENT.send(xstsRequest, HttpResponse.BodyHandlers.ofString());
                JsonObject xstsJson = JsonParser.parseString(xstsResponse.body()).getAsJsonObject();
                if (xstsJson.has("XErr")) {
                    statusCallback.accept("No Xbox account found.");
                    return;
                }
                String xstsToken = xstsJson.get("Token").getAsString();
                String xstsUhs = xstsJson.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();

                statusCallback.accept("Authenticating with Minecraft...");
                JsonObject mcReqParams = new JsonObject();
                mcReqParams.addProperty("identityToken", "XBL3.0 x=" + xstsUhs + ";" + xstsToken);

                HttpRequest mcRequest = HttpRequest.newBuilder()
                        .uri(URI.create("https://api.minecraftservices.com/authentication/login_with_xbox"))
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(mcReqParams.toString()))
                        .build();

                HttpResponse<String> mcResponse = HTTP_CLIENT.send(mcRequest, HttpResponse.BodyHandlers.ofString());
                JsonObject mcJson = JsonParser.parseString(mcResponse.body()).getAsJsonObject();
                if (mcJson.has("error")) {
                    statusCallback.accept("Minecraft auth error.");
                    return;
                }
                String mcToken = mcJson.get("access_token").getAsString();

                HttpRequest storeRequest = HttpRequest.newBuilder()
                        .uri(URI.create("https://api.minecraftservices.com/entitlements/mcstore"))
                        .header("Authorization", "Bearer " + mcToken)
                        .GET()
                        .build();
                HttpResponse<String> storeResponse = HTTP_CLIENT.send(storeRequest, HttpResponse.BodyHandlers.ofString());
                JsonObject storeJson = JsonParser.parseString(storeResponse.body()).getAsJsonObject();
                if (storeJson.getAsJsonArray("items").size() == 0) {
                    statusCallback.accept("User does not own Minecraft!");
                    return;
                }

                statusCallback.accept("Fetching Profile...");
                HttpRequest profileRequest = HttpRequest.newBuilder()
                        .uri(URI.create("https://api.minecraftservices.com/minecraft/profile"))
                        .header("Authorization", "Bearer " + mcToken)
                        .GET()
                        .build();

                HttpResponse<String> profileResponse = HTTP_CLIENT.send(profileRequest, HttpResponse.BodyHandlers.ofString());
                JsonObject profileJson = JsonParser.parseString(profileResponse.body()).getAsJsonObject();
                if (profileJson.has("error")) {
                    statusCallback.accept("Failed to get profile.");
                    return;
                }
                String mcUsername = profileJson.get("name").getAsString();
                String mcUuidString = profileJson.get("id").getAsString();
                UUID mcUuid = UUID.fromString(mcUuidString.replaceFirst(
                        "(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5"
                ));

                statusCallback.accept("Success: " + mcUsername);

                Session newSession = new Session(mcUsername, mcUuid, mcToken, Optional.empty(), Optional.empty());
                successCallback.accept(newSession);
            } catch (Exception e) {
                e.printStackTrace();
                statusCallback.accept("Error: " + e.getMessage());
            }
        });
    }
}
