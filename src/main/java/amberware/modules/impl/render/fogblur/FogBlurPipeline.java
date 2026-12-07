package amberware.modules.impl.render.fogblur;

import amberware.util.render.pipeline.KawaseBlurPipeline;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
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
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

public final class FogBlurPipeline {
    private static final int UNIFORM_SIZE = 256;
    private static final float NEAR = 0.05f;
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/fx/fogblur_composite"))
                    .withVertexShader(Identifier.of("amberware", "core/fx/fogblur_composite"))
                    .withFragmentShader(Identifier.of("amberware", "core/fx/fogblur_composite"))
                    .withVertexFormat(VertexFormats.EMPTY, DrawMode.TRIANGLES)
                    .withUniform("FogData", UniformType.UNIFORM_BUFFER)
                    .withSampler("DepthTex")
                    .withSampler("MinecraftTex")
                    .withSampler("BlurTex")
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    public record Params(int mode, int look, float start, float fadeWidth, float strength, int blurIterations, float blurOffset,
                         float tintMix, int color1, int color2, int color3, int color4,
                         boolean autoFocus, float focusDistance, float focusRange, float tiltCenter, float tiltBand,
                         float frost, float dreamGlow) {}

    private static GpuBuffer dummyVertexBuffer;
    private static GpuBuffer uniformBuffer;
    private static ByteBuffer uniformData;
    private static GpuTexture colorCopy;
    private static GpuTextureView colorCopyView;
    private static SimpleFramebuffer depthCopy;
    private static KawaseBlurPipeline kawaseBlur;
    private static int lastWidth = -1;
    private static int lastHeight = -1;

    private FogBlurPipeline() {}

    public static boolean draw(Params p) {
        if (!ensureBuffers()) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer fb = mc.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null || fb.getDepthAttachment() == null) return false;

        int fbW = fb.textureWidth;
        int fbH = fb.textureHeight;
        ensureTextures(fbW, fbH);
        if (colorCopy == null || depthCopy == null || depthCopy.getDepthAttachment() == null) return false;

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(fb.getColorAttachment(), colorCopy, 0, 0, 0, 0, 0, fbW, fbH);
        encoder.copyTextureToTexture(fb.getDepthAttachment(), depthCopy.getDepthAttachment(), 0, 0, 0, 0, 0, fbW, fbH);
        GpuTextureView depthView = depthCopy.getDepthAttachmentView();
        if (depthView == null) return false;

        GpuTextureView blurredView = kawaseBlur.blur(colorCopy, colorCopyView, fbW, fbH, p.blurIterations(), p.blurOffset());
        if (blurredView == null) blurredView = colorCopyView;

        float far = mc.options.getViewDistance().getValue() * 16f;
        writeUniforms(far, p);
        GpuBufferSlice slice = uniformBuffer.slice(0L, UNIFORM_SIZE);
        encoder.writeToBuffer(slice, uniformData);

        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:fogblur", fb.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("DepthTex", depthView, RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
            pass.bindTexture("MinecraftTex", colorCopyView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            pass.bindTexture("BlurTex", blurredView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            pass.setUniform("FogData", slice);
            pass.draw(0, 6);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void release() {
        if (colorCopyView != null) colorCopyView.close();
        if (colorCopy != null) colorCopy.close();
        if (depthCopy != null) depthCopy.delete();
        colorCopyView = null;
        colorCopy = null;
        depthCopy = null;
        lastWidth = lastHeight = -1;
    }

    private static boolean ensureBuffers() {
        if (kawaseBlur == null) kawaseBlur = new KawaseBlurPipeline();
        if (dummyVertexBuffer != null && uniformBuffer != null && uniformData != null) return true;
        try {
            ByteBuffer dummy = MemoryUtil.memAlloc(4);
            dummy.putInt(0).flip();
            dummyVertexBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:fogblur_dummy_vertex", 32, dummy);
            MemoryUtil.memFree(dummy);
            uniformBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:fogblur_uniform", 136, UNIFORM_SIZE);
            uniformData = MemoryUtil.memAlloc(UNIFORM_SIZE);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void ensureTextures(int width, int height) {
        if (colorCopy != null && width == lastWidth && height == lastHeight) return;
        release();
        colorCopy = RenderSystem.getDevice().createTexture(() -> "amberware:fogblur_color", 5, TextureFormat.RGBA8, width, height, 1, 1);
        colorCopyView = RenderSystem.getDevice().createTextureView(colorCopy);
        depthCopy = new SimpleFramebuffer("amberware_fogblur_depth", width, height, true);
        lastWidth = width;
        lastHeight = height;
    }

    private static void writeUniforms(float far, Params p) {
        uniformData.clear();
        uniformData.putFloat(NEAR).putFloat(far).putFloat(p.start()).putFloat(1f - p.tintMix());
        uniformData.putFloat(p.look()).putFloat(p.fadeWidth()).putFloat(p.strength()).putFloat(p.mode());
        putColor(p.color1());
        putColor(p.color2());
        putColor(p.color3());
        putColor(p.color4());
        uniformData.putFloat(p.autoFocus() ? 1f : 0f).putFloat(p.focusDistance()).putFloat(p.focusRange()).putFloat(p.tiltCenter());
        uniformData.putFloat(p.tiltBand()).putFloat(p.frost()).putFloat(p.dreamGlow())
                .putFloat((System.currentTimeMillis() % 100_000L) / 1000f);
        while (uniformData.position() < UNIFORM_SIZE) uniformData.put((byte) 0);
        uniformData.flip();
    }

    private static void putColor(int argb) {
        uniformData.putFloat((argb >> 16 & 0xFF) / 255f);
        uniformData.putFloat((argb >> 8 & 0xFF) / 255f);
        uniformData.putFloat((argb & 0xFF) / 255f);
        uniformData.putFloat((argb >>> 24) / 255f);
    }
}
