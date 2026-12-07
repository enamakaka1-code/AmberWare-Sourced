package amberware.modules.impl.render.glassblock;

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
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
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

public final class GlassBlockOutline {
    private static final int MIPS = 3;
    private static final RenderPipeline DOWN = kawase("down");
    private static final RenderPipeline UP = kawase("up");
    private static final RenderPipeline COMBINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/fx/glassblock_outline_combine"))
                    .withVertexShader(Identifier.of("amberware", "core/fx/glassblock_outline"))
                    .withFragmentShader(Identifier.of("amberware", "core/fx/glassblock_outline_combine"))
                    .withVertexFormat(VertexFormats.EMPTY, DrawMode.TRIANGLES)
                    .withUniform("OutlineData", UniformType.UNIFORM_BUFFER)
                    .withSampler("maskTexture")
                    .withSampler("glowTexture")
                    .withSampler("sceneTexture")
                    .withBlend(BlendFunction.LIGHTNING)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private final GpuTexture[] mips = new GpuTexture[MIPS];
    private final GpuTextureView[] mipViews = new GpuTextureView[MIPS];
    private final int[] mipW = new int[MIPS];
    private final int[] mipH = new int[MIPS];
    private GpuBuffer kawaseBuffer;
    private GpuBuffer combineBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer kawaseData;
    private ByteBuffer combineData;
    private int lastWidth;
    private int lastHeight;
    private boolean shimmer = true;
    private float shimmerWidth = 0.04f;
    private float shimmerPeriod = 5f;

    private static RenderPipeline kawase(String pass) {
        return RenderPipelines.register(
                RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                        .withLocation(Identifier.of("amberware", "pipeline/fx/glassblock_outline_" + pass))
                        .withVertexShader(Identifier.of("amberware", "core/fx/glassblock_outline"))
                        .withFragmentShader(Identifier.of("amberware", "core/fx/glassblock_outline_" + pass))
                        .withVertexFormat(VertexFormats.EMPTY, DrawMode.TRIANGLES)
                        .withUniform("KawaseOutlineData", UniformType.UNIFORM_BUFFER)
                        .withSampler("Sampler0")
                        .withBlend(BlendFunction.LIGHTNING)
                        .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                        .withDepthWrite(false)
                        .withCull(false)
                        .build()
        );
    }

    public void setShimmer(boolean enabled, float width, float periodSeconds) {
        this.shimmer = enabled;
        this.shimmerWidth = Math.max(0.005f, width);
        this.shimmerPeriod = Math.max(0.5f, periodSeconds);
    }

    private void ensureInitialized() {
        if (kawaseData != null) return;
        kawaseData = MemoryUtil.memAlloc(16);
        combineData = MemoryUtil.memAlloc(208);
        ByteBuffer dummy = MemoryUtil.memAlloc(4);
        dummy.putInt(0).flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:glassblock_outline_dummy", 32, dummy);
        MemoryUtil.memFree(dummy);
        kawaseBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:glassblock_outline_kawase", 136, 16L);
        combineBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:glassblock_outline_combine", 136, 208L);
    }

    private void ensureMips(int width, int height) {
        if (width == lastWidth && height == lastHeight && mips[0] != null) return;
        closeMips();
        int w = width, h = height;
        for (int i = 0; i < MIPS; i++) {
            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
            mipW[i] = w;
            mipH[i] = h;
            int fw = w, fh = h, idx = i;
            mips[i] = RenderSystem.getDevice().createTexture(() -> "amberware:glassblock_outline_mip_" + idx, 12, TextureFormat.RGBA8, fw, fh, 1, 1);
            mipViews[i] = RenderSystem.getDevice().createTextureView(mips[i]);
        }
        lastWidth = width;
        lastHeight = height;
    }

    private void closeMips() {
        for (int i = 0; i < MIPS; i++) {
            if (mipViews[i] != null) mipViews[i].close();
            if (mips[i] != null) mips[i].close();
            mipViews[i] = null;
            mips[i] = null;
        }
    }

    private void writeKawase(CommandEncoder encoder, float hx, float hy, float offset) {
        kawaseData.clear();
        kawaseData.putFloat(hx).putFloat(hy).putFloat(offset).putFloat(0f).flip();
        encoder.writeToBuffer(kawaseBuffer.slice(), kawaseData);
    }

    public void render(GpuTextureView mask, GpuTextureView target, int width, int height, float glowStrength,
                       int outlineWidth, int glowMode, int color) {
        ensureInitialized();
        ensureMips(width, height);
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);

        GpuTextureView input = mask;
        int inW = width, inH = height;
        for (int i = 0; i < MIPS; i++) {
            writeKawase(encoder, 0.5f / inW, 0.5f / inH, 1f);
            pass(encoder, DOWN, mipViews[i], input, linear, "down_" + i);
            input = mipViews[i];
            inW = mipW[i];
            inH = mipH[i];
        }
        float offset = Math.min(Math.max(0.5f, glowStrength / 4f), 4f);
        for (int i = MIPS - 1; i > 0; i--) {
            writeKawase(encoder, 0.5f / mipW[i], 0.5f / mipH[i], offset);
            pass(encoder, UP, mipViews[i - 1], mipViews[i], linear, "up_" + (i - 1));
        }

        long periodMs = (long) (shimmerPeriod * 1000f);
        float shimmerT = (System.currentTimeMillis() % periodMs) / (float) periodMs;
        combineData.clear();
        putColor(color);
        putColor(color);
        combineData.putFloat(1f / width).putFloat(1f / height).putFloat(outlineWidth).putFloat(0f);
        combineData.putFloat(glowMode).putFloat(0f).putFloat(shimmerT).putFloat(shimmer ? 1f : 0f);
        combineData.putFloat(shimmerWidth).putFloat(0f).putFloat(Math.max(8f, glowStrength + outlineWidth + 6f)).putFloat(0f);
        for (int i = 0; i < 8 * 4; i++) combineData.putFloat(0f);
        combineData.flip();
        encoder.writeToBuffer(combineBuffer.slice(), combineData);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        try (RenderPass rp = encoder.createRenderPass(() -> "amberware:glassblock_outline_combine", target, OptionalInt.empty())) {
            rp.setPipeline(COMBINE);
            rp.setVertexBuffer(0, dummyVertexBuffer);
            rp.bindTexture("maskTexture", mask, linear);
            rp.bindTexture("glowTexture", mipViews[0], linear);
            rp.bindTexture("sceneTexture", mask, linear);
            RenderSystem.bindDefaultUniforms(rp);
            rp.setUniform("DynamicTransforms", transforms);
            rp.setUniform("OutlineData", combineBuffer);
            rp.draw(0, 6);
        }
    }

    private void pass(CommandEncoder encoder, RenderPipeline pipeline, GpuTextureView target, GpuTextureView source,
                      GpuSampler sampler, String label) {
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        try (RenderPass rp = encoder.createRenderPass(() -> "amberware:glassblock_outline_" + label, target, OptionalInt.of(0))) {
            rp.setPipeline(pipeline);
            rp.setVertexBuffer(0, dummyVertexBuffer);
            rp.bindTexture("Sampler0", source, sampler);
            RenderSystem.bindDefaultUniforms(rp);
            rp.setUniform("DynamicTransforms", transforms);
            rp.setUniform("KawaseOutlineData", kawaseBuffer);
            rp.draw(0, 6);
        }
    }

    private void putColor(int argb) {
        combineData.putFloat((argb >> 16 & 0xFF) / 255f).putFloat((argb >> 8 & 0xFF) / 255f)
                .putFloat((argb & 0xFF) / 255f).putFloat((argb >>> 24) / 255f);
    }

    public void close() {
        closeMips();
        if (kawaseBuffer != null) kawaseBuffer.close();
        if (combineBuffer != null) combineBuffer.close();
        if (dummyVertexBuffer != null) dummyVertexBuffer.close();
        if (kawaseData != null) MemoryUtil.memFree(kawaseData);
        if (combineData != null) MemoryUtil.memFree(combineData);
        kawaseBuffer = combineBuffer = dummyVertexBuffer = null;
        kawaseData = combineData = null;
        lastWidth = lastHeight = 0;
    }
}
