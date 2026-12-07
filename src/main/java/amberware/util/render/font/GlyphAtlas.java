package amberware.util.render.font;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

final class GlyphAtlas {
    static final int PAGE_SIZE = 1024;
    private static final int PADDING = 1;

    static final GlyphAtlas INSTANCE = new GlyphAtlas();

    private final List<Page> pages = new ArrayList<>();

    static final class Page {
        final Identifier id;
        final NativeImage image;
        final NativeImageBackedTexture texture;
        int cursorX = PADDING;
        int cursorY = PADDING;
        int shelfHeight = 0;
        boolean dirty = false;

        Page(int index) {
            this.id = Identifier.of("amberware", "font/glyph_atlas_" + index);
            this.image = new NativeImage(PAGE_SIZE, PAGE_SIZE, false);
            this.image.fillRect(0, 0, PAGE_SIZE, PAGE_SIZE, 0);
            this.texture = new NativeImageBackedTexture(() -> "amberware glyph atlas " + index, image);
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);
        }

        boolean fits(int w, int h) {
            if (cursorX + w + PADDING <= PAGE_SIZE && cursorY + h + PADDING <= PAGE_SIZE) return true;
            return cursorY + shelfHeight + PADDING + h + PADDING <= PAGE_SIZE && w + 2 * PADDING <= PAGE_SIZE;
        }

        int[] place(int w, int h) {
            if (cursorX + w + PADDING > PAGE_SIZE) {
                cursorX = PADDING;
                cursorY += shelfHeight + PADDING;
                shelfHeight = 0;
            }
            int[] pos = {cursorX, cursorY};
            cursorX += w + PADDING;
            shelfHeight = Math.max(shelfHeight, h);
            return pos;
        }

        void uploadIfDirty() {
            if (!dirty) return;
            texture.upload();
            dirty = false;
        }
    }

    record Region(Page page, int x, int y) {}

    Region allocate(int w, int h) {
        if (w + 2 * PADDING > PAGE_SIZE || h + 2 * PADDING > PAGE_SIZE) return null;
        Page page = pages.isEmpty() ? null : pages.get(pages.size() - 1);
        if (page == null || !page.fits(w, h)) {
            page = new Page(pages.size());
            pages.add(page);
        }
        int[] pos = page.place(w, h);
        page.dirty = true;
        return new Region(page, pos[0], pos[1]);
    }

    void close() {
        for (Page page : pages) {
            MinecraftClient.getInstance().getTextureManager().destroyTexture(page.id);
        }
        pages.clear();
    }
}
