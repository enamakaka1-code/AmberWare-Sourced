package amberware.util.render.font;

import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class TrueTypeFont {
    private static final Logger LOGGER = LoggerFactory.getLogger("amberware/TrueTypeFont");

    static final float BASELINE = 0.95f;
    static final float LINE_HEIGHT = 1.2f;
    static final int SUBPIXEL_STEPS = 3;

    private static final byte[] COVERAGE_LUT = new byte[256];

    static {
        for (int i = 0; i < 256; i++) {
            COVERAGE_LUT[i] = (byte) Math.round(Math.pow(i / 255.0, 0.85) * 255.0);
        }
    }

    record GlyphInfo(FontFace face, int glyph, float advance) {}

    static final class Bitmap {
        static final Bitmap EMPTY = new Bitmap(null, 0, 0, 0, 0, 0, 0, 0, 0);

        final GlyphAtlas.Page page;
        final int offsetX, offsetY, width, height;
        final float u0, v0, u1, v1;

        Bitmap(GlyphAtlas.Page page, int offsetX, int offsetY, int width, int height,
               float u0, float v0, float u1, float v1) {
            this.page = page;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.width = width;
            this.height = height;
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
        }
    }

    private final String name;
    private final Identifier resourceId;
    private FontFace face;
    private boolean loaded = false;

    private final Map<Integer, GlyphInfo> glyphs = new HashMap<>();
    private final Map<Long, Bitmap> bitmaps = new HashMap<>();

    public TrueTypeFont(String name, Identifier resourceId) {
        this.name = name;
        this.resourceId = resourceId;
    }

    public String getName() {
        return name;
    }

    public void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        byte[] bytes = readResource(resourceId);
        if (bytes == null) {
            LOGGER.error("TrueType font not found: {}", resourceId);
            return;
        }
        face = FontFace.load(name, bytes, 0);
        if (face == null) {
            LOGGER.error("Failed to parse TrueType font: {}", resourceId);
        }
    }

    public boolean isUsable() {
        ensureLoaded();
        return face != null;
    }

    GlyphInfo glyph(int codepoint) {
        GlyphInfo info = glyphs.get(codepoint);
        if (info != null) return info;

        FontFace source = face;
        int index = face.glyphIndex(codepoint);
        if (index == 0 && !Character.isISOControl(codepoint)) {
            FontFace fallback = Fallbacks.find(codepoint);
            if (fallback != null) {
                source = fallback;
                index = fallback.glyphIndex(codepoint);
            }
        }
        info = new GlyphInfo(source, index, source.advance(index));
        glyphs.put(codepoint, info);
        return info;
    }

    static float kerning(GlyphInfo left, GlyphInfo right) {
        if (left == null || left.face != right.face) return 0f;
        return left.face.kerning(left.glyph, right.glyph);
    }

    Bitmap bitmap(int codepoint, GlyphInfo info, int quarterPixels, int subpixel) {
        long key = (codepoint & 0x1FFFFFL) | ((long) quarterPixels << 21) | ((long) subpixel << 42);
        Bitmap cached = bitmaps.get(key);
        if (cached != null) return cached;

        Bitmap bitmap = rasterize(info, quarterPixels / 4f, subpixel / (float) SUBPIXEL_STEPS);
        bitmaps.put(key, bitmap);
        return bitmap;
    }

    private static Bitmap rasterize(GlyphInfo info, float pixelSize, float shiftX) {
        FontFace.Raster raster = info.face.rasterize(info.glyph, pixelSize, shiftX);
        if (raster == null || raster.width() <= 0 || raster.height() <= 0) return Bitmap.EMPTY;
        int w = raster.width();
        int h = raster.height();

        GlyphAtlas.Region region = GlyphAtlas.INSTANCE.allocate(w, h);
        if (region == null) return Bitmap.EMPTY;

        byte[] pixels = raster.coverage();
        for (int row = 0; row < h; row++) {
            for (int col = 0; col < w; col++) {
                int coverage = COVERAGE_LUT[pixels[row * w + col] & 0xFF] & 0xFF;
                region.page().image.setColorArgb(region.x() + col, region.y() + row, (coverage << 24) | 0x00FFFFFF);
            }
        }

        float inv = 1f / GlyphAtlas.PAGE_SIZE;
        return new Bitmap(region.page(), raster.left(), -raster.top(), w, h,
                region.x() * inv, region.y() * inv, (region.x() + w) * inv, (region.y() + h) * inv);
    }

    public float getWidth(String text, float size) {
        if (text == null || text.isEmpty() || !isUsable()) return 0f;

        float width = 0f;
        float maxWidth = 0f;
        GlyphInfo previous = null;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            int skip = FormattingCodes.length(text, i);
            if (skip > 0) {
                i += skip;
                continue;
            }
            i += Character.charCount(cp);
            if (cp == '\n') {
                maxWidth = Math.max(maxWidth, width);
                width = 0f;
                previous = null;
                continue;
            }
            GlyphInfo info = glyph(cp);
            width += (kerning(previous, info) + info.advance) * size;
            previous = info;
        }
        return Math.max(maxWidth, width);
    }

    public float getLineHeight(float size) {
        return LINE_HEIGHT * size;
    }

    public float getAscent(float size) {
        return BASELINE * size;
    }

    public void close() {
        if (face != null) {
            face.close();
            face = null;
        }
        glyphs.clear();
        bitmaps.clear();
        loaded = false;
    }

    private static byte[] readResource(Identifier id) {
        try {
            Optional<Resource> resource = MinecraftClient.getInstance().getResourceManager().getResource(id);
            if (resource.isEmpty()) return null;
            try (InputStream in = resource.get().getInputStream()) {
                return in.readAllBytes();
            }
        } catch (Exception e) {
            LOGGER.error("Failed to read font {}", id, e);
            return null;
        }
    }

    static final class Fallbacks {
        private static final String BUNDLED = "amberware:fonts/font_fallback.ttf";
        private static final String[] SOURCES = {
                BUNDLED,
                "C:/Windows/Fonts/segoeui.ttf",
                "C:/Windows/Fonts/seguisym.ttf",
                "C:/Windows/Fonts/YuGothM.ttc",
                "C:/Windows/Fonts/msyh.ttc",
                "C:/Windows/Fonts/malgun.ttf",
                "/System/Library/Fonts/Hiragino Sans GB.ttc",
                "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
                "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc"
        };

        private static final List<FontFace> loaded = new ArrayList<>();
        private static int nextSource = 0;

        static FontFace find(int codepoint) {
            for (FontFace face : loaded) {
                if (face.glyphIndex(codepoint) != 0) return face;
            }
            while (nextSource < SOURCES.length) {
                FontFace face = load(SOURCES[nextSource++]);
                if (face == null) continue;
                loaded.add(face);
                if (face.glyphIndex(codepoint) != 0) return face;
            }
            return null;
        }

        private static FontFace load(String source) {
            try {
                byte[] bytes;
                if (source.equals(BUNDLED)) {
                    bytes = readResource(Identifier.of(source));
                } else {
                    Path file = Path.of(source);
                    bytes = Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
                }
                if (bytes == null) return null;
                LOGGER.info("Loaded fallback font {}", source);
                return FontFace.load(source, bytes, 0);
            } catch (Exception e) {
                LOGGER.debug("Skipping fallback font {}", source, e);
                return null;
            }
        }

        static void close() {
            loaded.forEach(FontFace::close);
            loaded.clear();
            nextSource = 0;
        }
    }
}
