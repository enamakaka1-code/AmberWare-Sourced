package cc.monolith.AtlasClient.util;

import java.nio.file.Path;

public class AtlasStorage {
    public static Path runtimeDirectory() {
        return Path.of(System.getProperty("java.io.tmpdir")).resolve("AtlasClient");
    }

    public static Path configDirectory() {
        return Path.of(System.getProperty("user.home")).resolve(".AtlasClient");
    }
}
