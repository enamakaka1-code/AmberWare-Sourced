package amberware.util.render.pipeline;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

final class MipmappedTextures {
    private static final int MAX_LEVELS = 8;

    private record Entry(GpuTexture texture, GpuTextureView view) {}

    private final Map<Identifier, Entry> entries = new HashMap<>();

    GpuTextureView get(Identifier id) {
        if (entries.containsKey(id)) {
            Entry entry = entries.get(id);
            return entry != null ? entry.view : null;
        }
        Entry entry = build(id);
        entries.put(id, entry);
        return entry != null ? entry.view : null;
    }

    private static Entry build(Identifier id) {
        Optional<Resource> resource = MinecraftClient.getInstance().getResourceManager().getResource(id);
        if (resource.isEmpty()) return null;

        NativeImage level;
        try (InputStream in = resource.get().getInputStream()) {
            level = NativeImage.read(in);
        } catch (Exception e) {
            return null;
        }

        int width = level.getWidth();
        int height = level.getHeight();
        int levels = 1;
        while (levels < MAX_LEVELS && (width >> levels) > 0 && (height >> levels) > 0) levels++;

        GpuTexture texture = RenderSystem.getDevice().createTexture(() -> "amberware mipmapped " + id,
                GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, TextureFormat.RGBA8, width, height, 1, levels);
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

        for (int i = 0; i < levels; i++) {
            encoder.writeToTexture(texture, level, i, 0, 0, 0, level.getWidth(), level.getHeight(), 0, 0);
            if (i + 1 < levels) {
                NativeImage next = downsample(level);
                level.close();
                level = next;
            }
        }
        level.close();
        return new Entry(texture, RenderSystem.getDevice().createTextureView(texture));
    }

    private static NativeImage downsample(NativeImage src) {
        int w = Math.max(1, src.getWidth() / 2);
        int h = Math.max(1, src.getHeight() / 2);
        NativeImage dst = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                long a = 0, r = 0, g = 0, b = 0;
                for (int dy = 0; dy < 2; dy++) {
                    for (int dx = 0; dx < 2; dx++) {
                        int c = src.getColorArgb(Math.min(x * 2 + dx, src.getWidth() - 1), Math.min(y * 2 + dy, src.getHeight() - 1));
                        int ca = c >>> 24;
                        a += ca;
                        r += (long) ((c >> 16) & 0xFF) * ca;
                        g += (long) ((c >> 8) & 0xFF) * ca;
                        b += (long) (c & 0xFF) * ca;
                    }
                }
                int argb = a == 0 ? 0 : (int) ((a / 4) << 24 | (r / a) << 16 | (g / a) << 8 | (b / a));
                dst.setColorArgb(x, y, argb);
            }
        }
        return dst;
    }

    void close() {
        for (Entry entry : entries.values()) {
            if (entry == null) continue;
            entry.view.close();
            entry.texture.close();
        }
        entries.clear();
    }
}
