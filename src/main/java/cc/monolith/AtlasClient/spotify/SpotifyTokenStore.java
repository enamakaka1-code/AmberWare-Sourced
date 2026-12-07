package cc.monolith.AtlasClient.spotify;

import cc.monolith.AtlasClient.util.AtlasStorage;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

public final class SpotifyTokenStore {
    private final Path directory = AtlasStorage.configDirectory();
    private final Path hudFile = directory.resolve("spotify-hud.properties");

    public SpotifyTokenStore() {
        ensureDirectory();
    }

    public HudLayout loadHudLayout(int defaultX, int defaultY, int defaultWidth, int defaultHeight) {
        Properties properties = new Properties();
        try {
            ensureDirectory();
            if (Files.exists(hudFile)) {
                try (var input = Files.newInputStream(hudFile)) {
                    properties.load(input);
                }
            }
            int x = parse(properties.getProperty("x"), defaultX);
            int y = parse(properties.getProperty("y"), defaultY);
            int width = parse(properties.getProperty("width"), defaultWidth);
            int height = parse(properties.getProperty("height"), defaultHeight);
            return new HudLayout(x, y, width, height);
        } catch (Exception ignored) {
            return new HudLayout(defaultX, defaultY, defaultWidth, defaultHeight);
        }
    }

    public void saveHudLayout(int x, int y, int width, int height) {
        Properties properties = new Properties();
        properties.setProperty("x", Integer.toString(x));
        properties.setProperty("y", Integer.toString(y));
        properties.setProperty("width", Integer.toString(width));
        properties.setProperty("height", Integer.toString(height));
        try {
            ensureDirectory();
            Path temporary = directory.resolve("spotify-hud.tmp");
            try (var output = Files.newOutputStream(temporary)) {
                properties.store(output, "AtlasClient SpotifyHUD layout");
            }
            moveReplacing(temporary, hudFile);
        } catch (IOException ignored) {
        }
    }

    private void ensureDirectory() {
        try {
            Files.createDirectories(directory);
        } catch (IOException ignored) {
        }
    }

    private static int parse(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static void moveReplacing(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public record HudLayout(int x, int y, int width, int height) {
    }
}
