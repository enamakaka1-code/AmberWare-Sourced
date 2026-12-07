package amberware.screens.clickgui.window;

import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class ModuleDescriptions {
    private static final Identifier FILE = Identifier.of("amberware", "module_descriptions.txt");
    private static Map<String, String> descriptions;

    private ModuleDescriptions() {}

    public static String get(String moduleName) {
        if (descriptions == null) load();
        return descriptions.get(moduleName.toLowerCase());
    }

    private static void load() {
        descriptions = new HashMap<>();
        try {
            Optional<Resource> resource = MinecraftClient.getInstance().getResourceManager().getResource(FILE);
            if (resource.isEmpty()) return;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.get().getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    int split = line.indexOf('|');
                    if (line.isEmpty() || line.startsWith("#") || split <= 0) continue;
                    descriptions.put(line.substring(0, split).trim().toLowerCase(), line.substring(split + 1).trim());
                }
            }
        } catch (Exception ignored) {}
    }
}
