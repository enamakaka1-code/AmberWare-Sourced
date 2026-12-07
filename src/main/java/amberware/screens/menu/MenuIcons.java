package amberware.screens.menu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class MenuIcons {
    private record Entry(Identifier id, int stamp) {
    }

    private static final Map<String, Entry> CACHE = new HashMap<>();

    private MenuIcons() {
    }

    public static Identifier server(String key, byte[] png) {
        if (png == null || png.length == 0) return null;
        int stamp = png.length * 31 + png[png.length / 2];
        return upload("server_" + sanitise(key), png, stamp);
    }

    public static Identifier world(String key, Path iconPath) {
        if (iconPath == null || !Files.isRegularFile(iconPath)) return null;
        try {
            byte[] bytes = Files.readAllBytes(iconPath);
            return upload("world_" + sanitise(key), bytes, bytes.length);
        } catch (Exception e) {
            return null;
        }
    }

    private static Identifier upload(String name, byte[] png, int stamp) {
        Entry cached = CACHE.get(name);
        if (cached != null && cached.stamp() == stamp) return cached.id();

        MinecraftClient client = MinecraftClient.getInstance();
        try {
            NativeImage image = NativeImage.read(png);
            Identifier id = Identifier.of("amberware", "menu_icon/" + name);
            if (cached != null) client.getTextureManager().destroyTexture(cached.id());
            client.getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> name, image));
            CACHE.put(name, new Entry(id, stamp));
            return id;
        } catch (Exception e) {
            CACHE.put(name, new Entry(null, stamp));
            return null;
        }
    }

    private static String sanitise(String key) {
        return key.toLowerCase().replaceAll("[^a-z0-9_.-]", "_");
    }
}
