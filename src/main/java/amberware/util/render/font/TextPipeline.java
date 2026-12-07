package amberware.util.render.font;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;
import amberware.util.render.Render2D;

import java.nio.ByteBuffer;
import java.util.OptionalDouble;
import java.util.OptionalInt;

public class TextPipeline {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/smooth_font"))
                    .withVertexShader(Identifier.of("amberware", "core/smooth_font"))
                    .withFragmentShader(Identifier.of("amberware", "core/smooth_font"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("FontData", UniformType.UNIFORM_BUFFER)
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build());

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private static final int MAX_GLYPHS = 256;
    private static final int FLOATS_PER_GLYPH = 16;
    private static final int BUFFER_SIZE = 64 + MAX_GLYPHS * FLOATS_PER_GLYPH * 4;

    private final float[] batch = new float[MAX_GLYPHS * FLOATS_PER_GLYPH];
    private int batchCount = 0;
    private GlyphAtlas.Page batchPage = null;

    private ByteBuffer dataBuffer;
    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;

    private void ensureBuffers() {
        if (dataBuffer != null) return;
        dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE);
        uniformBuffer = RenderSystem.getDevice().createBuffer(
                () -> "amberware:text_uniform", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, BUFFER_SIZE);

        ByteBuffer dummy = MemoryUtil.memAlloc(4);
        dummy.putInt(0).flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "amberware:text_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummy);
        MemoryUtil.memFree(dummy);
    }

    public void drawText(TrueTypeFont font, String text, float x, float y, float size, int color) {
        drawText(font, text, x, y, size, color, 0f, 0f, 0f);
    }

    public void drawText(TrueTypeFont font, String text, float x, float y, float size, int color,
                         float rotation, float pivotX, float pivotY) {
        if (text == null || text.isEmpty() || size <= 0f || ((color >>> 24) == 0)) return;
        if (MinecraftClient.getInstance().getFramebuffer() == null || !font.isUsable()) return;
        ensureBuffers();

        float guiScale = Render2D.getFixedGuiScale();
        float pixelSize = size * guiScale;
        int quarterPixels = Math.max(1, Math.round(pixelSize * 4f));
        float rotationRad = (float) Math.toRadians(rotation);

        double startX = x * guiScale;
        double penX = startX;
        int baseline = Math.round((y + TrueTypeFont.BASELINE * size) * guiScale);
        int lineAdvance = Math.round(TrueTypeFont.LINE_HEIGHT * pixelSize);

        int currentColor = color;
        TrueTypeFont.GlyphInfo previous = null;

        for (int i = 0; i < text.length(); ) {
            int skip = FormattingCodes.length(text, i);
            if (skip > 0) {
                currentColor = FormattingCodes.apply(text, i, currentColor, color);
                i += skip;
                continue;
            }
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);

            if (cp == '\n') {
                penX = startX;
                baseline += lineAdvance;
                previous = null;
                continue;
            }

            TrueTypeFont.GlyphInfo info = font.glyph(cp);
            penX += TrueTypeFont.kerning(previous, info) * pixelSize;
            previous = info;

            double pixelX = Math.floor(penX);
            int subpixel = (int) Math.round((penX - pixelX) * TrueTypeFont.SUBPIXEL_STEPS);
            if (subpixel == TrueTypeFont.SUBPIXEL_STEPS) {
                pixelX += 1;
                subpixel = 0;
            }

            TrueTypeFont.Bitmap bitmap = font.bitmap(cp, info, quarterPixels, subpixel);
            if (bitmap.width > 0) {
                addGlyph(bitmap,
                        (float) ((pixelX + bitmap.offsetX) / guiScale),
                        (baseline + bitmap.offsetY) / guiScale,
                        bitmap.width / guiScale, bitmap.height / guiScale,
                        currentColor, rotationRad, pivotX, pivotY);
            }
            penX += info.advance() * pixelSize;
        }

        flush();
    }

    public void drawCenteredText(TrueTypeFont font, String text, float x, float y, float size, int color) {
        drawText(font, text, x - font.getWidth(text, size) / 2f, y, size, color);
    }

    public void drawCenteredText(TrueTypeFont font, String text, float x, float y, float size, int color, float rotation) {
        float width = font.getWidth(text, size);
        float height = font.getLineHeight(size);
        drawText(font, text, x - width / 2f, y, size, color, rotation, x, y + height / 2f);
    }

    public void drawTextWithOutline(TrueTypeFont font, String text, float x, float y, float size,
                                    int color, float outlineWidth, int outlineColor, float rotation) {
        if (outlineWidth > 0) {
            float off = Math.max(0.5f, outlineWidth);
            float diag = off * 0.7071f;
            float[][] offsets = off >= 1f
                    ? new float[][]{{-off, 0}, {off, 0}, {0, -off}, {0, off}, {-diag, -diag}, {diag, -diag}, {-diag, diag}, {diag, diag}}
                    : new float[][]{{-off, 0}, {off, 0}, {0, -off}, {0, off}};
            for (float[] o : offsets) {
                drawText(font, text, x + o[0], y + o[1], size, outlineColor, rotation, x, y);
            }
        }
        drawText(font, text, x, y, size, color, rotation, x, y);
    }

    private void addGlyph(TrueTypeFont.Bitmap bitmap, float x, float y, float w, float h,
                          int color, float rotation, float pivotX, float pivotY) {
        if (batchPage != null && (batchPage != bitmap.page || batchCount >= MAX_GLYPHS)) {
            flush();
        }
        batchPage = bitmap.page;

        int o = batchCount * FLOATS_PER_GLYPH;
        batch[o] = x;
        batch[o + 1] = y;
        batch[o + 2] = w;
        batch[o + 3] = h;
        batch[o + 4] = bitmap.u0;
        batch[o + 5] = bitmap.v0;
        batch[o + 6] = bitmap.u1;
        batch[o + 7] = bitmap.v1;
        batch[o + 8] = ((color >> 16) & 0xFF) / 255f;
        batch[o + 9] = ((color >> 8) & 0xFF) / 255f;
        batch[o + 10] = (color & 0xFF) / 255f;
        batch[o + 11] = ((color >>> 24) & 0xFF) / 255f;
        batch[o + 12] = rotation;
        batch[o + 13] = pivotX;
        batch[o + 14] = pivotY;
        batch[o + 15] = 0f;
        batchCount++;
    }

    public void flush() {
        if (batchCount == 0 || batchPage == null) return;

        MinecraftClient client = MinecraftClient.getInstance();
        GlyphAtlas.Page page = batchPage;
        int count = batchCount;
        batchCount = 0;
        batchPage = null;
        if (client.getFramebuffer() == null) return;

        page.uploadIfDirty();
        GpuTexture gpuTexture = page.texture.getGlTexture();
        if (gpuTexture == null) return;

        float guiScale = Render2D.getFixedGuiScale();
        dataBuffer.clear();
        dataBuffer.putFloat(client.getWindow().getFramebufferWidth() / guiScale);
        dataBuffer.putFloat(client.getWindow().getFramebufferHeight() / guiScale);
        dataBuffer.putFloat(guiScale);
        dataBuffer.putFloat(0f);
        for (int i = 0; i < 8; i++) dataBuffer.putFloat(0f);
        dataBuffer.putInt(count).putInt(0).putInt(0).putInt(0);
        for (int i = 0; i < count * FLOATS_PER_GLYPH; i++) dataBuffer.putFloat(batch[i]);
        dataBuffer.flip();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(0, dataBuffer.remaining()), dataBuffer);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        GpuTextureView textureView = RenderSystem.getDevice().createTextureView(gpuTexture);

        try (RenderPass pass = encoder.createRenderPass(
                () -> "amberware:text",
                client.getFramebuffer().getColorAttachmentView(),
                OptionalInt.empty(),
                client.getFramebuffer().getDepthAttachmentView(),
                OptionalDouble.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("Sampler0", textureView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("FontData", uniformBuffer);
            pass.draw(0, count * 6);
        } finally {
            textureView.close();
        }
    }

    public void close() {
        if (dataBuffer != null) {
            MemoryUtil.memFree(dataBuffer);
            dataBuffer = null;
        }
        if (uniformBuffer != null) {
            uniformBuffer.close();
            uniformBuffer = null;
        }
        if (dummyVertexBuffer != null) {
            dummyVertexBuffer.close();
            dummyVertexBuffer = null;
        }
        batchCount = 0;
        batchPage = null;
    }
}
