package amberware.modules.impl.render.rezero;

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

public final class ReZeroRenderer {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/rezero"))
                    .withVertexShader(Identifier.of("amberware", "core/rezero"))
                    .withFragmentShader(Identifier.of("amberware", "core/rezero"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("ReZeroData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withoutBlend()
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final int UNIFORM_SIZE = 7 * 16 + 64;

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

    private final Matrix4f scratch = new Matrix4f();

    public static final class FrameData {
        public float time;
        public float heartbeat;
        public float health = 1f;
        public float death;
        public float anchorX, anchorY, anchorZ;
        public float miasma, frost, seal, grading;
        public float miasmaR = 0.42f, miasmaG = 0.10f, miasmaB = 0.58f;
        public float sealRadius = 3.2f;
        public float sealR = 0.70f, sealG = 0.86f, sealB = 1.0f;
        public float sealSpin = 1f;
        public float frostR = 0.72f, frostG = 0.88f, frostB = 1.0f;
    }

    public void render(FrameData frame, Matrix4f modelView) {
        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || !framebuffer.useDepthAttachment || framebuffer.getColorAttachment() == null) return;

        int width = framebuffer.textureWidth;
        int height = framebuffer.textureHeight;
        if (width <= 0 || height <= 0) return;

        ensureResources();
        ensureTextures(width, height);
        writeUniforms(frame, modelView, width, height);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), uniformData);
        encoder.copyTextureToTexture(framebuffer.getColorAttachment(), sceneTexture, 0, 0, 0, 0, 0, width, height);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(modelView, COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        try (RenderPass pass = encoder.createRenderPass(
                () -> "amberware:rezero",
                framebuffer.getColorAttachmentView(),
                OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("ReZeroData", uniformBuffer);
            pass.bindTexture("SceneSampler", sceneView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            pass.bindTexture("DepthSampler", framebuffer.getDepthAttachmentView(),
                    RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.draw(0, 3);
        }
    }

    private void writeUniforms(FrameData f, Matrix4f modelView, int width, int height) {
        ByteBuffer b = uniformData;
        b.clear();

        b.putFloat(f.time).putFloat(f.heartbeat).putFloat(f.health).putFloat(f.death);
        b.putFloat(f.anchorX).putFloat(f.anchorY).putFloat(f.anchorZ)
                .putFloat((float) width / Math.max(1, height));
        b.putFloat(f.miasma).putFloat(f.frost).putFloat(f.seal).putFloat(f.grading);
        b.putFloat(f.miasmaR).putFloat(f.miasmaG).putFloat(f.miasmaB).putFloat(f.sealRadius);
        b.putFloat(f.sealR).putFloat(f.sealG).putFloat(f.sealB).putFloat(f.sealSpin);
        b.putFloat(f.frostR).putFloat(f.frostG).putFloat(f.frostB).putFloat(0f);
        scratch.set(modelView).invert();
        scratch.get(b.position(), b);
        b.position(b.position() + 64);
        b.putFloat(1f / Math.max(1, width)).putFloat(1f / Math.max(1, height)).putFloat(0f).putFloat(0f);

        b.flip();
    }

    private void ensureResources() {
        if (uniformData == null) {
            uniformData = MemoryUtil.memAlloc(UNIFORM_SIZE);
        }
        if (uniformBuffer == null) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "amberware:rezero_uniforms",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    UNIFORM_SIZE);
        }
        if (dummyVertexBuffer == null) {
            ByteBuffer dummy = MemoryUtil.memAlloc(4);
            dummy.putInt(0).flip();
            dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "amberware:rezero_dummy", GpuBuffer.USAGE_VERTEX, dummy);
            MemoryUtil.memFree(dummy);
        }
    }

    private void ensureTextures(int width, int height) {
        if (sceneTexture != null && width == textureWidth && height == textureHeight) return;
        releaseTextures();
        sceneTexture = RenderSystem.getDevice().createTexture(() -> "amberware:rezero_scene",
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

    public void close() {
        releaseTextures();
        if (uniformBuffer != null) {
            uniformBuffer.close();
            uniformBuffer = null;
        }
        if (dummyVertexBuffer != null) {
            dummyVertexBuffer.close();
            dummyVertexBuffer = null;
        }
        if (uniformData != null) {
            MemoryUtil.memFree(uniformData);
            uniformData = null;
        }
    }
}
