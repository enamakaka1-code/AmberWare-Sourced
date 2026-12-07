package amberware.modules.impl.render.motionblur;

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
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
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

public final class MotionBlurRenderer {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/motion_blur"))
                    .withVertexShader(Identifier.of("amberware", "core/motion_blur"))
                    .withFragmentShader(Identifier.of("amberware", "core/motion_blur"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("MotionBlurData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withoutBlend()
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final int UNIFORM_SIZE = 64 + 64 + 16 + 16;

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer uniformData;

    private GpuTexture sceneTexture;
    private GpuTextureView sceneView;
    private int textureWidth;
    private int textureHeight;

    public void render(Matrix4f invViewProj, Matrix4f prevViewProj, Vector3f motion, float strength, int samples,
                       float maxBlur, Matrix4f modelView) {
        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || !framebuffer.useDepthAttachment || framebuffer.getColorAttachment() == null) return;

        int width = framebuffer.textureWidth;
        int height = framebuffer.textureHeight;
        if (width <= 0 || height <= 0) return;

        ensureResources();
        ensureTextures(width, height);

        ByteBuffer b = uniformData;
        b.clear();
        invViewProj.get(b.position(), b);
        b.position(b.position() + 64);
        prevViewProj.get(b.position(), b);
        b.position(b.position() + 64);
        b.putFloat(motion.x).putFloat(motion.y).putFloat(motion.z).putFloat(strength);
        b.putFloat(samples).putFloat(maxBlur).putFloat(1f / width).putFloat(1f / height);
        b.flip();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), uniformData);
        encoder.copyTextureToTexture(framebuffer.getColorAttachment(), sceneTexture, 0, 0, 0, 0, 0, width, height);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(modelView, COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        try (RenderPass pass = encoder.createRenderPass(
                () -> "amberware:motion_blur",
                framebuffer.getColorAttachmentView(),
                OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("MotionBlurData", uniformBuffer);
            pass.bindTexture("SceneSampler", sceneView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            pass.bindTexture("DepthSampler", framebuffer.getDepthAttachmentView(),
                    RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.draw(0, 3);
        }
    }

    private void ensureResources() {
        if (uniformData == null) {
            uniformData = MemoryUtil.memAlloc(UNIFORM_SIZE);
        }
        if (uniformBuffer == null) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "amberware:motion_blur_uniforms",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    UNIFORM_SIZE);
        }
        if (dummyVertexBuffer == null) {
            ByteBuffer dummy = MemoryUtil.memAlloc(4);
            dummy.putInt(0).flip();
            dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "amberware:motion_blur_dummy", GpuBuffer.USAGE_VERTEX, dummy);
            MemoryUtil.memFree(dummy);
        }
    }

    private void ensureTextures(int width, int height) {
        if (sceneTexture != null && width == textureWidth && height == textureHeight) return;
        releaseTextures();
        sceneTexture = RenderSystem.getDevice().createTexture(() -> "amberware:motion_blur_scene",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.RGBA8, width, height, 1, 1);
        sceneView = RenderSystem.getDevice().createTextureView(sceneTexture);
        textureWidth = width;
        textureHeight = height;
    }

    private void releaseTextures() {
        if (sceneView != null) sceneView.close();
        if (sceneTexture != null) sceneTexture.close();
        sceneView = null;
        sceneTexture = null;
    }
}
