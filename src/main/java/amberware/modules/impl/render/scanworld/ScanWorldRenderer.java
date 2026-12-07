package amberware.modules.impl.render.scanworld;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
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
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

public final class ScanWorldRenderer {
    private static final Identifier SHADER = Identifier.of("amberware", "core/fx/scanworld_composite");
    private static final BlendFunction ADDITIVE = new BlendFunction(SourceFactor.ONE, DestFactor.ONE, SourceFactor.ONE, DestFactor.ONE);
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/fx/scanworld_composite"))
                    .withVertexShader(SHADER)
                    .withFragmentShader(SHADER)
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("ScanData", UniformType.UNIFORM_BUFFER)
                    .withSampler("DepthSampler")
                    .withBlend(ADDITIVE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final int UNIFORM_BYTES = 256;
    private static final int UNIFORM_RING = 16;
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    public static final class Look {
        public float duration = 2.5f, bandWidth = 10f, maxRadius = 80f, tail = 0.3f;
        public float sharpness = 10f, gridSize = 1f, spacing = 2f;
        public int style, maxWaves = 8;
        public boolean cylinder;
        public int innerColor, edgeColor, lineColor;
    }

    private static ScanWorldRenderer instance;

    private final List<ScanWave> waves = new CopyOnWriteArrayList<>();
    private final GpuBuffer[] uniformRing = new GpuBuffer[UNIFORM_RING];
    private final Matrix4f inverseView = new Matrix4f();
    private int ringIndex;
    private ByteBuffer scratch;
    private GpuTexture depthCopy;
    private GpuTextureView depthCopyView;
    private int copyWidth, copyHeight;

    private ScanWorldRenderer() {}

    public static ScanWorldRenderer getInstance() {
        if (instance == null) instance = new ScanWorldRenderer();
        return instance;
    }

    public void add(ScanWave wave, int cap) {
        while (waves.size() >= Math.max(1, cap)) waves.remove(0);
        waves.add(wave);
    }

    public void clear() {
        waves.clear();
    }

    public boolean isIdle() {
        return waves.isEmpty();
    }

    public void render(Matrix4f viewMatrix, Look look, Supplier<Vec3d> followCenter) {
        long now = System.currentTimeMillis();
        waves.removeIf(w -> w.progress(now, look.duration) >= 1f);
        if (waves.isEmpty()) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer fb = mc.getFramebuffer();
        if (fb == null || fb.getDepthAttachment() == null || fb.getColorAttachmentView() == null) return;
        int width = fb.textureWidth, height = fb.textureHeight;
        if (width <= 0 || height <= 0) return;

        prepare(width, height);
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(fb.getDepthAttachment(), depthCopy, 0, 0, 0, 0, 0, width, height);
        inverseView.set(viewMatrix).invert();
        Vec3d camera = mc.gameRenderer.getCamera().getCameraPos();
        Vec3d follow = null;

        for (ScanWave wave : waves) {
            float progress = wave.progress(now, look.duration);
            float envelope = ScanWave.envelope(progress, look.tail);
            if (envelope <= 0.002f) continue;
            if (wave.follow) {
                if (follow == null) follow = followCenter.get();
                if (follow != null) wave.center = follow;
            }
            pass(encoder, fb, width, height, camera, wave.center, progress * look.maxRadius, envelope, look);
        }
    }

    private void pass(CommandEncoder encoder, Framebuffer fb, int width, int height, Vec3d camera, Vec3d center,
                      float radius, float envelope, Look look) {
        ByteBuffer b = scratch;
        b.clear();
        inverseView.get(b.position(), b);
        b.position(b.position() + 64);
        b.putFloat((float) camera.x).putFloat((float) camera.y).putFloat((float) camera.z).putFloat(0f);
        b.putFloat((float) center.x).putFloat((float) center.y).putFloat((float) center.z).putFloat(radius);
        color(b, look.innerColor);
        color(b, look.edgeColor);
        color(b, look.lineColor);
        b.putFloat(width).putFloat(height).putFloat(look.bandWidth).putFloat((System.currentTimeMillis() % 1_000_000L) / 1000f);
        b.putFloat(envelope).putFloat(look.style).putFloat(look.gridSize).putFloat(look.sharpness);
        b.putFloat(look.cylinder ? 1f : 0f).putFloat(look.spacing).putFloat(0f).putFloat(0f);
        b.flip();

        GpuBuffer uniform = nextUniform();
        encoder.writeToBuffer(uniform.slice(0L, b.remaining()), b);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:scanworld", fb.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("ScanData", uniform);
            pass.bindTexture("DepthSampler", depthCopyView, RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
            pass.draw(0, 3);
        }
    }

    private static void color(ByteBuffer b, int argb) {
        b.putFloat((argb >> 16 & 0xFF) / 255f).putFloat((argb >> 8 & 0xFF) / 255f)
                .putFloat((argb & 0xFF) / 255f).putFloat((argb >>> 24) / 255f);
    }

    private GpuBuffer nextUniform() {
        GpuBuffer buffer = uniformRing[ringIndex];
        if (buffer == null) {
            int index = ringIndex;
            buffer = RenderSystem.getDevice().createBuffer(() -> "amberware:scanworld_uniform_" + index,
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_BYTES);
            uniformRing[ringIndex] = buffer;
        }
        ringIndex = (ringIndex + 1) % UNIFORM_RING;
        return buffer;
    }

    private void prepare(int width, int height) {
        if (scratch == null) scratch = MemoryUtil.memAlloc(UNIFORM_BYTES);
        if (depthCopy != null && width == copyWidth && height == copyHeight) return;
        releaseDepth();
        depthCopy = RenderSystem.getDevice().createTexture(() -> "amberware:scanworld_depth",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.DEPTH32, width, height, 1, 1);
        depthCopyView = RenderSystem.getDevice().createTextureView(depthCopy);
        copyWidth = width;
        copyHeight = height;
    }

    private void releaseDepth() {
        if (depthCopyView != null) depthCopyView.close();
        if (depthCopy != null) depthCopy.close();
        depthCopyView = null;
        depthCopy = null;
    }

    public void close() {
        releaseDepth();
        for (int i = 0; i < uniformRing.length; i++) {
            if (uniformRing[i] != null) uniformRing[i].close();
            uniformRing[i] = null;
        }
        if (scratch != null) MemoryUtil.memFree(scratch);
        scratch = null;
        waves.clear();
    }
}
