package amberware.modules.impl.render.colorgrade;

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
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

public final class ColorGradePipeline {
    private static final int UNIFORM_SIZE = 256;
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/fx/colorgrade_composite"))
                    .withVertexShader(Identifier.of("amberware", "core/fx/colorgrade_composite"))
                    .withFragmentShader(Identifier.of("amberware", "core/fx/colorgrade_composite"))
                    .withVertexFormat(VertexFormats.EMPTY, DrawMode.TRIANGLES)
                    .withUniform("GradeData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneTex")
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    public static final class Grade {
        public float exposure = 1f, contrast = 1f, saturation = 1f, temperature;
        public int tintColor = 0xFF808080;
        public float tintAmount;
        public int shadowColor = 0xFF808080, highlightColor = 0xFF808080;
        public float split, balance;
        public int monoColor = 0xFFFFFFFF;
        public float mono, thermal;
        public int posterize;
        public float vignette, vignetteSoftness = 0.6f, grain, aberration;
        public int hurtColor = 0xFFC81414;
        public float hurt;
        public float strength = 1f;
    }

    private static GpuBuffer dummyVertices;
    private static GpuBuffer uniforms;
    private static ByteBuffer data;
    private static GpuTexture sceneCopy;
    private static GpuTextureView sceneCopyView;
    private static int copyWidth = -1, copyHeight = -1;

    private ColorGradePipeline() {}

    public static void draw(Grade g) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer fb = mc.getFramebuffer();
        if (fb == null || fb.getColorAttachment() == null || fb.getColorAttachmentView() == null) return;
        int w = fb.textureWidth, h = fb.textureHeight;
        if (w <= 0 || h <= 0 || !prepare(w, h)) return;

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(fb.getColorAttachment(), sceneCopy, 0, 0, 0, 0, 0, w, h);
        write(g, w, h);
        GpuBufferSlice slice = uniforms.slice(0L, UNIFORM_SIZE);
        encoder.writeToBuffer(slice, data);

        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:colorgrade", fb.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertices);
            pass.bindTexture("SceneTex", sceneCopyView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            pass.setUniform("GradeData", slice);
            pass.draw(0, 6);
        }
    }

    public static void release() {
        if (sceneCopyView != null) sceneCopyView.close();
        if (sceneCopy != null) sceneCopy.close();
        sceneCopyView = null;
        sceneCopy = null;
        copyWidth = copyHeight = -1;
    }

    private static boolean prepare(int w, int h) {
        try {
            if (dummyVertices == null) {
                ByteBuffer dummy = MemoryUtil.memAlloc(4);
                dummy.putInt(0).flip();
                dummyVertices = RenderSystem.getDevice().createBuffer(() -> "amberware:colorgrade_dummy", GpuBuffer.USAGE_VERTEX, dummy);
                MemoryUtil.memFree(dummy);
            }
            if (uniforms == null) {
                uniforms = RenderSystem.getDevice().createBuffer(() -> "amberware:colorgrade_uniform",
                        GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_SIZE);
                data = MemoryUtil.memAlloc(UNIFORM_SIZE);
            }
            if (sceneCopy == null || w != copyWidth || h != copyHeight) {
                release();
                sceneCopy = RenderSystem.getDevice().createTexture(() -> "amberware:colorgrade_scene",
                        GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, w, h, 1, 1);
                sceneCopyView = RenderSystem.getDevice().createTextureView(sceneCopy);
                copyWidth = w;
                copyHeight = h;
            }
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void write(Grade g, int w, int h) {
        ByteBuffer b = data;
        b.clear();
        b.putFloat(g.exposure).putFloat(g.contrast).putFloat(g.saturation).putFloat(g.temperature);
        rgb(b, g.tintColor).putFloat(g.tintAmount);
        rgb(b, g.shadowColor).putFloat(g.split);
        rgb(b, g.highlightColor).putFloat(g.balance);
        rgb(b, g.monoColor).putFloat(g.mono);
        b.putFloat(g.thermal).putFloat(g.posterize).putFloat(g.vignette).putFloat(g.vignetteSoftness);
        b.putFloat(g.grain).putFloat(g.aberration).putFloat((System.currentTimeMillis() % 100_000L) / 1000f).putFloat(g.strength);
        rgb(b, g.hurtColor).putFloat(g.hurt);
        b.putFloat(w).putFloat(h).putFloat(0f).putFloat(0f);
        while (b.position() < UNIFORM_SIZE) b.put((byte) 0);
        b.flip();
    }

    private static ByteBuffer rgb(ByteBuffer b, int argb) {
        return b.putFloat((argb >> 16 & 0xFF) / 255f).putFloat((argb >> 8 & 0xFF) / 255f).putFloat((argb & 0xFF) / 255f);
    }
}
