package amberware.modules.impl.render.shaderesp;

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
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

public final class ShaderEspPipeline {
    private static final int MAX_MIPS = 5;
    private static final int ESP_UBO_SIZE = 144;
    private static final Identifier VSH = Identifier.of("amberware", "core/fx/shaderesp_glow");

    private static final RenderPipeline DOWN = blurPipeline("down");
    private static final RenderPipeline UP = blurPipeline("up");
    private static final RenderPipeline COMBINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/fx/shaderesp_combine"))
                    .withVertexShader(VSH)
                    .withFragmentShader(Identifier.of("amberware", "core/fx/shaderesp_combine"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("EspData", UniformType.UNIFORM_BUFFER)
                    .withSampler("maskTexture")
                    .withSampler("glowTexture")
                    .withBlend(BlendFunction.LIGHTNING)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static RenderPipeline blurPipeline(String pass) {
        return RenderPipelines.register(
                RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                        .withLocation(Identifier.of("amberware", "pipeline/fx/shaderesp_" + pass))
                        .withVertexShader(VSH)
                        .withFragmentShader(Identifier.of("amberware", "core/fx/shaderesp_" + pass))
                        .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                        .withUniform("EspKawaseData", UniformType.UNIFORM_BUFFER)
                        .withSampler("Sampler0")
                        .withBlend(BlendFunction.LIGHTNING)
                        .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                        .withDepthWrite(false)
                        .withCull(false)
                        .build());
    }

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    public static final class Params {
        public int color = 0xFFFF4D55;
        public int secondColor = 0xFFFFB347;
        public boolean entityColours;
        public int fillStyle = 1;
        public float patternScale = 1f;
        public float patternSpeed = 1f;
        public int maxLevels = 5;
        public int friendColor = 0xFF55FF55;
        public boolean friendEnabled = true;
        public float opacity = 1f;
        public float saturation = 1f;
        public boolean glowEnabled = true;
        public float glowRadius = 0.5f;
        public float glowStrength = 1.4f;
        public float glowFalloff = 1.2f;
        public boolean fillEnabled = true;
        public float fillOpacity = 0.35f;
        public float innerGlow = 0.5f;
        public boolean outlineEnabled = true;
        public int outlineWidth = 2;
        public int outlineMode;
        public float outlineStrength = 1.5f;
        public float outlineWhite = 0.5f;
        public boolean pulseEnabled;
        public float pulseSpeed = 1f;
        public float pulseAmount = 0.3f;
        public boolean shimmerEnabled;
        public float shimmerWidth = 0.04f;
        public float shimmerPeriodSec = 5f;
        public float shimmerBrightness = 0.8f;
    }

    private final GpuTexture[] mipTextures = new GpuTexture[MAX_MIPS];
    private final GpuTextureView[] mipViews = new GpuTextureView[MAX_MIPS];
    private final int[] mipWidths = new int[MAX_MIPS];
    private final int[] mipHeights = new int[MAX_MIPS];
    private GpuBuffer kawaseBuffer;
    private GpuBuffer espBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer kawaseData;
    private ByteBuffer espData;
    private boolean initialized;
    private int lastWidth, lastHeight;

    private void ensureInitialized() {
        if (initialized) return;
        kawaseData = MemoryUtil.memAlloc(16);
        espData = MemoryUtil.memAlloc(ESP_UBO_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4);
        dummy.putInt(0).flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:shaderesp_dummy", GpuBuffer.USAGE_VERTEX, dummy);
        MemoryUtil.memFree(dummy);
        kawaseBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:shaderesp_kawase",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16L);
        espBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:shaderesp_data",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, ESP_UBO_SIZE);
        initialized = true;
    }

    private void ensureMips(int width, int height) {
        if (width == lastWidth && height == lastHeight && mipTextures[0] != null) return;
        closeMips();
        int w = width, h = height;
        for (int i = 0; i < MAX_MIPS; i++) {
            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
            mipWidths[i] = w;
            mipHeights[i] = h;
            int fw = w, fh = h, index = i;
            mipTextures[i] = RenderSystem.getDevice().createTexture(() -> "amberware:shaderesp_mip_" + index,
                    GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, fw, fh, 1, 1);
            mipViews[i] = RenderSystem.getDevice().createTextureView(mipTextures[i]);
        }
        lastWidth = width;
        lastHeight = height;
    }

    public void render(GpuTextureView maskView, GpuTextureView targetView, int width, int height, Params p) {
        ensureInitialized();
        ensureMips(width, height);
        float radius = clamp(p.glowRadius, 0f, 1f);
        int levels = Math.max(1, Math.min(Math.min(MAX_MIPS, p.maxLevels), 1 + Math.round(radius * 4f)));
        float upOffset = 0.5f + radius * 3.5f;
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);

        GpuTextureView input = maskView;
        int inputW = width, inputH = height;
        for (int i = 0; i < levels; i++) {
            writeKawase(encoder, 0.5f / inputW, 0.5f / inputH, 1f);
            blurPass(encoder, DOWN, input, mipViews[i], linear, "down_" + i);
            input = mipViews[i];
            inputW = mipWidths[i];
            inputH = mipHeights[i];
        }
        for (int i = levels - 1; i > 0; i--) {
            writeKawase(encoder, 0.5f / mipWidths[i], 0.5f / mipHeights[i], upOffset);
            blurPass(encoder, UP, mipViews[i], mipViews[i - 1], linear, "up_" + (i - 1));
        }

        writeEsp(encoder, width, height, p);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:shaderesp_combine", targetView, OptionalInt.empty())) {
            pass.setPipeline(COMBINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("maskTexture", maskView, linear);
            pass.bindTexture("glowTexture", mipViews[0], linear);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("EspData", espBuffer);
            pass.draw(0, 6);
        }
    }

    private void blurPass(CommandEncoder encoder, RenderPipeline pipeline, GpuTextureView src, GpuTextureView dst,
                          GpuSampler sampler, String label) {
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:shaderesp_" + label, dst, OptionalInt.of(0))) {
            pass.setPipeline(pipeline);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("Sampler0", src, sampler);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("EspKawaseData", kawaseBuffer);
            pass.draw(0, 6);
        }
    }

    private void writeKawase(CommandEncoder encoder, float halfX, float halfY, float offset) {
        kawaseData.clear();
        kawaseData.putFloat(halfX).putFloat(halfY).putFloat(offset).putFloat(0f).flip();
        encoder.writeToBuffer(kawaseBuffer.slice(), kawaseData);
    }

    private void writeEsp(CommandEncoder encoder, int width, int height, Params p) {
        ByteBuffer b = espData;
        b.clear();
        putRgb(b, p.color);
        b.putFloat(clamp(p.opacity, 0f, 1f));
        putRgb(b, p.friendColor);
        b.putFloat(p.friendEnabled ? 1f : 0f);
        putRgb(b, p.secondColor);
        b.putFloat(0f);
        b.putFloat(1f / width).putFloat(1f / height).putFloat(Math.max(0, Math.min(5, p.outlineWidth))).putFloat(p.outlineMode);
        b.putFloat(Math.max(0f, p.glowStrength)).putFloat(Math.max(0.05f, p.glowFalloff))
                .putFloat(Math.max(0f, p.fillOpacity)).putFloat(Math.max(0f, p.innerGlow));
        b.putFloat(Math.max(0f, p.outlineStrength)).putFloat(clamp(p.outlineWhite, 0f, 1f))
                .putFloat(p.glowEnabled ? 1f : 0f).putFloat(p.fillEnabled ? 1f : 0f);
        b.putFloat(phase(p.shimmerPeriodSec)).putFloat(p.shimmerEnabled ? 1f : 0f)
                .putFloat(Math.max(0.005f, p.shimmerWidth)).putFloat(Math.max(0f, p.shimmerBrightness));
        b.putFloat(p.pulseEnabled ? clamp(p.pulseAmount, 0f, 1f) : 0f).putFloat(phase(1f / Math.max(0.05f, p.pulseSpeed)))
                .putFloat(Math.max(0f, p.saturation)).putFloat(p.outlineEnabled ? 1f : 0f);
        b.putFloat(p.entityColours ? 1f : 0f).putFloat(p.fillStyle).putFloat(Math.max(0.1f, p.patternScale))
                .putFloat((System.currentTimeMillis() % 3_600_000L) / 1000f * p.patternSpeed);
        b.flip();
        encoder.writeToBuffer(espBuffer.slice(), b);
    }

    private static void putRgb(ByteBuffer b, int argb) {
        b.putFloat((argb >> 16 & 0xFF) / 255f).putFloat((argb >> 8 & 0xFF) / 255f).putFloat((argb & 0xFF) / 255f);
    }

    private static float clamp(float v, float min, float max) {
        return v < min ? min : Math.min(v, max);
    }

    private static float phase(float periodSec) {
        long periodMs = Math.max(1L, (long) (periodSec * 1000f));
        return (float) (System.currentTimeMillis() % periodMs) / periodMs;
    }

    private void closeMips() {
        for (int i = 0; i < MAX_MIPS; i++) {
            if (mipViews[i] != null) mipViews[i].close();
            if (mipTextures[i] != null) mipTextures[i].close();
            mipViews[i] = null;
            mipTextures[i] = null;
        }
    }

    public void close() {
        closeMips();
        if (kawaseBuffer != null) kawaseBuffer.close();
        if (espBuffer != null) espBuffer.close();
        if (dummyVertexBuffer != null) dummyVertexBuffer.close();
        if (kawaseData != null) MemoryUtil.memFree(kawaseData);
        if (espData != null) MemoryUtil.memFree(espData);
        kawaseBuffer = espBuffer = dummyVertexBuffer = null;
        kawaseData = espData = null;
        initialized = false;
        lastWidth = lastHeight = 0;
    }
}
