package amberware.util.render.font;

import net.minecraft.client.font.FreeTypeUtil;
import org.lwjgl.PointerBuffer;
import org.lwjgl.CLongBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FT_Vector;
import org.lwjgl.util.freetype.FreeType;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

final class FontFace {
    record Raster(int width, int height, int left, int top, byte[] coverage) {}

    final String name;
    final float emScale;

    private final FT_Face face;
    private final ByteBuffer data;
    private final boolean hasKerning;
    private final Map<Long, Float> kerningCache = new HashMap<>();
    private final Map<Integer, Float> advanceCache = new HashMap<>();
    private long currentSize = -1;

    private FontFace(String name, FT_Face face, ByteBuffer data) {
        this.name = name;
        this.face = face;
        this.data = data;
        this.emScale = 1f / face.units_per_EM();
        this.hasKerning = FreeType.FT_HAS_KERNING(face);
    }

    static FontFace load(String name, byte[] bytes, int collectionIndex) {
        ByteBuffer buffer = MemoryUtil.memAlloc(bytes.length);
        buffer.put(bytes).flip();
        synchronized (FreeTypeUtil.LOCK) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer out = stack.mallocPointer(1);
                int error = FreeType.FT_New_Memory_Face(FreeTypeUtil.initialize(), buffer, collectionIndex, out);
                if (error != 0 || out.get(0) == 0L) {
                    MemoryUtil.memFree(buffer);
                    return null;
                }
                return new FontFace(name, FT_Face.create(out.get(0)), buffer);
            }
        }
    }

    int glyphIndex(int codepoint) {
        synchronized (FreeTypeUtil.LOCK) {
            return FreeType.FT_Get_Char_Index(face, codepoint);
        }
    }

    float advance(int glyph) {
        Float cached = advanceCache.get(glyph);
        if (cached != null) return cached;
        float advance = 0f;
        synchronized (FreeTypeUtil.LOCK) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                CLongBuffer out = stack.mallocCLong(1);
                if (FreeType.FT_Get_Advance(face, glyph, FreeType.FT_LOAD_NO_SCALE, out) == 0) {
                    advance = out.get(0) * emScale;
                }
            }
        }
        advanceCache.put(glyph, advance);
        return advance;
    }

    float kerning(int left, int right) {
        if (!hasKerning) return 0f;
        long key = ((long) left << 32) | (right & 0xFFFFFFFFL);
        Float cached = kerningCache.get(key);
        if (cached != null) return cached;
        float kerning = 0f;
        synchronized (FreeTypeUtil.LOCK) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                FT_Vector vec = FT_Vector.malloc(stack);
                if (FreeType.FT_Get_Kerning(face, left, right, FreeType.FT_KERNING_UNSCALED, vec) == 0) {
                    kerning = vec.x() * emScale;
                }
            }
        }
        kerningCache.put(key, kerning);
        return kerning;
    }

    Raster rasterize(int glyph, float pixelSize, float shiftX) {
        synchronized (FreeTypeUtil.LOCK) {
            long size = Math.round(pixelSize * 64f);
            if (size != currentSize) {
                if (FreeType.FT_Set_Char_Size(face, 0, size, 72, 72) != 0) return null;
                currentSize = size;
            }
            try (MemoryStack stack = MemoryStack.stackPush()) {
                FT_Vector delta = FT_Vector.calloc(stack).x(Math.round(shiftX * 64f)).y(0);
                FreeType.FT_Set_Transform(face, null, delta);
                if (FreeType.FT_Load_Glyph(face, glyph, FreeType.FT_FT_LOAD_TARGET_LIGHT | FreeType.FT_LOAD_NO_BITMAP) != 0) return null;
                FT_GlyphSlot slot = face.glyph();
                if (slot == null || FreeType.FT_Render_Glyph(slot, FreeType.FT_RENDER_MODE_LIGHT) != 0) return null;

                FT_Bitmap bitmap = slot.bitmap();
                int w = bitmap.width();
                int h = bitmap.rows();
                if (w <= 0 || h <= 0) return new Raster(0, 0, 0, 0, new byte[0]);

                int pitch = bitmap.pitch();
                ByteBuffer pixels = bitmap.buffer(Math.abs(pitch) * h);
                byte[] coverage = new byte[w * h];
                for (int row = 0; row < h; row++) {
                    int src = pitch >= 0 ? row * pitch : (h - 1 - row) * -pitch;
                    for (int col = 0; col < w; col++) {
                        coverage[row * w + col] = pixels.get(src + col);
                    }
                }
                return new Raster(w, h, slot.bitmap_left(), slot.bitmap_top(), coverage);
            } finally {
                FreeType.FT_Set_Transform(face, null, null);
            }
        }
    }

    void close() {
        kerningCache.clear();
        advanceCache.clear();
    }
}
