package amberware.modules.impl.render.celestial;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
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

public final class CelestialRenderer {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/celestial"))
                    .withVertexShader(Identifier.of("amberware", "core/celestial"))
                    .withFragmentShader(Identifier.of("amberware", "core/celestial"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("SkyData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withSampler("SkySampler")
                    .withoutBlend()
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline BAKE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder()
                    .withLocation(Identifier.of("amberware", "pipeline/celestial_bake"))
                    .withVertexShader(Identifier.of("amberware", "core/celestial_bake"))
                    .withFragmentShader(Identifier.of("amberware", "core/celestial_bake"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("SkyData", UniformType.UNIFORM_BUFFER)
                    .withoutBlend()
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final int BAKE_WIDTH = 2048;
    private static final int BAKE_HEIGHT = 1024;

    private static final int UNIFORM_SIZE = 14 * 16 + 64;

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

    private GpuTexture bakeTexture;
    private GpuTextureView bakeView;
    private int bakedLook = Integer.MIN_VALUE;

    private final Matrix4f scratch = new Matrix4f();

    public static final class FrameData {
        public float time, daylight, rain, starRotation;
        public float sunX, sunY, sunZ, sunSize = 0.012f;
        public float moonX, moonY, moonZ, moonSize;
        public float skyLoR, skyLoG, skyLoB, aspect = 1.78f;
        public float skyHiR, skyHiG, skyHiB, clouds;
        public float planetX, planetY, planetZ, planetSize;
        public float planetR, planetG, planetB, ringAmount;
        public float ringR, ringG, ringB, ringOpening = 0.35f;
        public float neb1R, neb1G, neb1B, nebulaStrength;
        public float neb2R, neb2G, neb2B, starDensity = 1f;
        public float auroraR, auroraG, auroraB, auroraStrength;
        public float meteors, secondSun, galaxy, master = 1f;
        public float sunGlow = 1f, moonPhase;
        public float moonR = 0.86f, moonG = 0.86f, moonB = 0.82f;
        public int lookHash;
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
        bakeIfNeeded(encoder, frame.lookHash);
        encoder.copyTextureToTexture(framebuffer.getColorAttachment(), sceneTexture, 0, 0, 0, 0, 0, width, height);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(modelView, COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        try (RenderPass pass = encoder.createRenderPass(
                () -> "amberware:celestial",
                framebuffer.getColorAttachmentView(),
                OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("SkyData", uniformBuffer);
            pass.bindTexture("SceneSampler", sceneView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            pass.bindTexture("DepthSampler", framebuffer.getDepthAttachmentView(),
                    RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
            pass.bindTexture("SkySampler", bakeView, RenderSystem.getSamplerCache()
                    .get(AddressMode.REPEAT, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false));
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.draw(0, 3);
        }
    }

    private void writeUniforms(FrameData f, Matrix4f modelView, int width, int height) {
        ByteBuffer b = uniformData;
        b.clear();

        b.putFloat(f.time).putFloat(f.daylight).putFloat(f.rain).putFloat(f.starRotation);
        b.putFloat(f.sunX).putFloat(f.sunY).putFloat(f.sunZ).putFloat(f.sunSize);
        b.putFloat(f.moonX).putFloat(f.moonY).putFloat(f.moonZ).putFloat(f.moonSize);
        b.putFloat(f.skyLoR).putFloat(f.skyLoG).putFloat(f.skyLoB)
                .putFloat((float) width / Math.max(1, height));
        b.putFloat(f.skyHiR).putFloat(f.skyHiG).putFloat(f.skyHiB).putFloat(f.clouds);
        b.putFloat(f.planetX).putFloat(f.planetY).putFloat(f.planetZ).putFloat(f.planetSize);
        b.putFloat(f.planetR).putFloat(f.planetG).putFloat(f.planetB).putFloat(f.ringAmount);
        b.putFloat(f.ringR).putFloat(f.ringG).putFloat(f.ringB).putFloat(f.ringOpening);
        b.putFloat(f.neb1R).putFloat(f.neb1G).putFloat(f.neb1B).putFloat(f.nebulaStrength);
        b.putFloat(f.neb2R).putFloat(f.neb2G).putFloat(f.neb2B).putFloat(f.starDensity);
        b.putFloat(f.auroraR).putFloat(f.auroraG).putFloat(f.auroraB).putFloat(f.auroraStrength);
        b.putFloat(f.meteors).putFloat(f.secondSun).putFloat(f.galaxy).putFloat(f.master);
        b.putFloat(1f / Math.max(1, width)).putFloat(1f / Math.max(1, height))
                .putFloat(f.sunGlow).putFloat(f.moonPhase);
        b.putFloat(f.moonR).putFloat(f.moonG).putFloat(f.moonB).putFloat(0f);
        scratch.set(modelView).invert();
        scratch.get(b.position(), b);
        b.position(b.position() + 64);

        b.flip();
    }

    private void bakeIfNeeded(CommandEncoder encoder, int lookHash) {
        if (bakeTexture == null) {
            bakeTexture = RenderSystem.getDevice().createTexture(() -> "amberware:celestial_bake",
                    GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING,
                    TextureFormat.RGBA8, BAKE_WIDTH, BAKE_HEIGHT, 1, 1);
            bakeView = RenderSystem.getDevice().createTextureView(bakeTexture);
            bakedLook = Integer.MIN_VALUE;
        }
        if (bakedLook == lookHash) return;
        bakedLook = lookHash;

        try (RenderPass pass = encoder.createRenderPass(
                () -> "amberware:celestial_bake", bakeView, OptionalInt.of(0))) {
            pass.setPipeline(BAKE_PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("SkyData", uniformBuffer);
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
                    () -> "amberware:celestial_uniforms",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    UNIFORM_SIZE);
        }
        if (dummyVertexBuffer == null) {
            ByteBuffer dummy = MemoryUtil.memAlloc(4);
            dummy.putInt(0).flip();
            dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "amberware:celestial_dummy", GpuBuffer.USAGE_VERTEX, dummy);
            MemoryUtil.memFree(dummy);
        }
    }

    private void ensureTextures(int width, int height) {
        if (sceneTexture != null && width == textureWidth && height == textureHeight) return;
        releaseTextures();
        sceneTexture = RenderSystem.getDevice().createTexture(() -> "amberware:celestial_scene",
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

    private void releaseBake() {
        if (bakeView != null) bakeView.close();
        if (bakeTexture != null) bakeTexture.close();
        bakeView = null;
        bakeTexture = null;
        bakedLook = Integer.MIN_VALUE;
    }

    public void close() {
        releaseTextures();
        releaseBake();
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
