package amberware.util.render.font;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

public class FontRenderer {
    private static final Logger LOGGER = LoggerFactory.getLogger("amberware/FontRenderer");

    private final TextPipeline textPipeline = new TextPipeline();
    private final FontPipeline msdfPipeline = new FontPipeline();

    private final Map<String, TrueTypeFont> ttfFonts = new HashMap<>();
    private final Map<String, FontAtlas> msdfFonts = new HashMap<>();
    private boolean initialized = false;

    public void loadFont(String name, String path) {
        Identifier ttfId = Identifier.of("amberware", "fonts/" + path + ".ttf");
        var resourceManager = MinecraftClient.getInstance().getResourceManager();

        if (resourceManager != null && resourceManager.getResource(ttfId).isPresent()) {
            TrueTypeFont shared = null;
            for (TrueTypeFont font : ttfFonts.values()) {
                if (font.getName().equals(path)) shared = font;
            }
            ttfFonts.put(name, shared != null ? shared : new TrueTypeFont(path, ttfId));
            return;
        }

        Identifier jsonId = Identifier.of("amberware", "fonts/" + path + ".json");
        Identifier textureId = Identifier.of("amberware", "fonts/" + path + ".png");
        msdfFonts.put(name, new FontAtlas(jsonId, textureId));
    }

    public void loadAllFonts(Map<String, String> registry) {
        registry.forEach(this::loadFont);
    }

    public void initialize() {
        if (initialized) return;
        long start = System.currentTimeMillis();
        ttfFonts.values().forEach(TrueTypeFont::ensureLoaded);
        msdfFonts.values().forEach(FontAtlas::forceLoad);
        initialized = true;
        LOGGER.info("Fonts initialized ({} TrueType, {} MSDF) in {}ms",
                ttfFonts.size(), msdfFonts.size(), System.currentTimeMillis() - start);
    }

    public boolean isInitialized() {
        return initialized;
    }

    public FontAtlas getFont(String name) {
        return msdfFonts.get(name);
    }

    public TrueTypeFont getTrueTypeFont(String name) {
        return ttfFonts.get(name);
    }

    public void drawText(String fontName, String text, float x, float y, float size, int color) {
        TrueTypeFont ttf = ttfFonts.get(fontName);
        if (ttf != null) {
            textPipeline.drawText(ttf, text, x, y, size, color);
            return;
        }
        FontAtlas atlas = msdfFonts.get(fontName);
        if (atlas != null) {
            msdfPipeline.drawText(atlas, text, x, y, size, color, 0, 0, 0);
        }
    }

    public void drawText(String fontName, String text, float x, float y, float size, int color, float rotation) {
        TrueTypeFont ttf = ttfFonts.get(fontName);
        if (ttf != null) {
            float width = ttf.getWidth(text, size);
            float height = ttf.getLineHeight(size);
            textPipeline.drawText(ttf, text, x, y, size, color, rotation, x + width / 2f, y + height / 2f);
            return;
        }
        FontAtlas atlas = msdfFonts.get(fontName);
        if (atlas != null) {
            msdfPipeline.drawText(atlas, text, x, y, size, color, 0, 0, rotation);
        }
    }

    public void drawTextWithOutline(String fontName, String text, float x, float y, float size,
                                    int color, float outlineWidth, int outlineColor) {
        drawTextWithOutline(fontName, text, x, y, size, color, outlineWidth, outlineColor, 0f);
    }

    public void drawTextWithOutline(String fontName, String text, float x, float y, float size,
                                    int color, float outlineWidth, int outlineColor, float rotation) {
        TrueTypeFont ttf = ttfFonts.get(fontName);
        if (ttf != null) {
            textPipeline.drawTextWithOutline(ttf, text, x, y, size, color, outlineWidth, outlineColor, rotation);
            return;
        }
        FontAtlas atlas = msdfFonts.get(fontName);
        if (atlas != null) {
            msdfPipeline.drawText(atlas, text, x, y, size, color, outlineWidth, outlineColor, rotation);
        }
    }

    public void drawCenteredText(String fontName, String text, float x, float y, float size, int color) {
        TrueTypeFont ttf = ttfFonts.get(fontName);
        if (ttf != null) {
            textPipeline.drawCenteredText(ttf, text, x, y, size, color);
            return;
        }
        FontAtlas atlas = msdfFonts.get(fontName);
        if (atlas != null) {
            float width = msdfPipeline.getTextWidth(atlas, text, size);
            msdfPipeline.drawText(atlas, text, Math.round(x - width / 2f), Math.round(y), size, color, 0, 0, 0);
        }
    }

    public void drawCenteredText(String fontName, String text, float x, float y, float size, int color, float rotation) {
        TrueTypeFont ttf = ttfFonts.get(fontName);
        if (ttf != null) {
            textPipeline.drawCenteredText(ttf, text, x, y, size, color, rotation);
            return;
        }
        FontAtlas atlas = msdfFonts.get(fontName);
        if (atlas != null) {
            float width = msdfPipeline.getTextWidth(atlas, text, size);
            float height = msdfPipeline.getTextHeight(atlas, text, size);
            msdfPipeline.drawTextRotatedAroundPoint(atlas, text, Math.round(x - width / 2f), Math.round(y), size, color,
                    0, 0, rotation, Math.round(x), Math.round(y + height / 2f));
        }
    }

    public void drawIconCentered(String fontName, String icon, float cx, float cy, float size, int color) {
        FontAtlas atlas = msdfFonts.get(fontName);
        if (atlas == null || icon == null || icon.isEmpty()) {
            drawCenteredText(fontName, icon, cx, cy - size / 2f, size, color);
            return;
        }
        atlas.ensureLoaded();
        Glyph glyph = atlas.getGlyph(icon.codePointAt(0));
        if (glyph == null) return;
        float scale = size / atlas.getFontSize();
        float x = cx - (glyph.xOffset + glyph.width / 2f) * scale;
        float y = cy - (glyph.yOffset + glyph.height / 2f) * scale;
        msdfPipeline.drawText(atlas, icon, x, y, size, color, 0, 0, 0);
    }

    public float getTextWidth(String fontName, String text, float size) {
        TrueTypeFont ttf = ttfFonts.get(fontName);
        if (ttf != null) return ttf.getWidth(text, size);
        FontAtlas atlas = msdfFonts.get(fontName);
        return atlas != null ? msdfPipeline.getTextWidth(atlas, text, size) : 0f;
    }

    public float getLineHeight(String fontName, float size) {
        TrueTypeFont ttf = ttfFonts.get(fontName);
        if (ttf != null) return ttf.getLineHeight(size);
        FontAtlas atlas = msdfFonts.get(fontName);
        return atlas != null ? (atlas.getLineHeight() / atlas.getFontSize()) * size : size;
    }

    public float getTextHeight(String fontName, String text, float size) {
        TrueTypeFont ttf = ttfFonts.get(fontName);
        if (ttf != null) return ttf.getAscent(size);
        FontAtlas atlas = msdfFonts.get(fontName);
        return atlas != null ? msdfPipeline.getTextHeight(atlas, text, size) : size;
    }

    public void close() {
        textPipeline.close();
        msdfPipeline.close();
        ttfFonts.values().forEach(TrueTypeFont::close);
        TrueTypeFont.Fallbacks.close();
        GlyphAtlas.INSTANCE.close();
        ttfFonts.clear();
        msdfFonts.clear();
        initialized = false;
    }
}
