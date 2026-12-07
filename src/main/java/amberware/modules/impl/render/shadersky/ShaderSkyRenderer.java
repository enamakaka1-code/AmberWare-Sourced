package amberware.modules.impl.render.shadersky;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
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
import java.util.OptionalDouble;
import java.util.OptionalInt;

public final class ShaderSkyRenderer {
    private static final Identifier SHADER = Identifier.of("amberware", "core/fx/shadersky");
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/fx/shadersky"))
                    .withVertexShader(SHADER)
                    .withFragmentShader(SHADER)
                    .withVertexFormat(VertexFormats.POSITION, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("ShaderSkyData", UniformType.UNIFORM_BUFFER)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final int UNIFORM_SIZE = 96;
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    public static final class Frame {
        public int mode;
        public int primary = 0xFF7C3AED, secondary = 0xFF1E1B4B, accent = 0xFFFFFFFF;
        public float opacity = 1f, speed = 1f, scale = 1.1f, intensity = 1f, stars = 0.75f;
        public float quality = 1f;
        public float horizonGlow;
        public boolean vanillaBlend;
    }

    private GpuBuffer uniformBuffer;
    private GpuBuffer cubeBuffer;
    private ByteBuffer data;
    private long startTime = System.currentTimeMillis();

    public void resetTime() {
        startTime = System.currentTimeMillis();
    }

    public void render(Frame f) {
        if (f.opacity <= 0.001f) return;
        Framebuffer fb = MinecraftClient.getInstance().getFramebuffer();
        if (fb == null || fb.getColorAttachmentView() == null) return;
        ensureResources();
        writeUniforms(fb.textureWidth, fb.textureHeight, f);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), data);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:shadersky", fb.getColorAttachmentView(),
                OptionalInt.empty(), fb.getDepthAttachmentView(), OptionalDouble.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, cubeBuffer);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("ShaderSkyData", uniformBuffer);
            pass.draw(0, 36);
        }
    }

    private void writeUniforms(int width, int height, Frame f) {
        float alpha = f.opacity;
        ByteBuffer b = data;
        b.clear();
        b.putFloat(width).putFloat(height).putFloat((System.currentTimeMillis() - startTime) / 1000f).putFloat(alpha);
        putColor(b, f.primary, alpha);
        putColor(b, f.secondary, alpha);
        putColor(b, f.accent, alpha);
        b.putFloat(f.mode).putFloat(f.speed).putFloat(f.scale).putFloat(f.intensity);
        b.putFloat(f.stars).putFloat(f.vanillaBlend ? 1f : 0f).putFloat(f.quality).putFloat(f.horizonGlow);
        b.flip();
    }

    private static void putColor(ByteBuffer b, int argb, float alpha) {
        b.putFloat((argb >> 16 & 0xFF) / 255f).putFloat((argb >> 8 & 0xFF) / 255f).putFloat((argb & 0xFF) / 255f)
                .putFloat((argb >>> 24) / 255f * alpha);
    }

    private void ensureResources() {
        if (data != null) return;
        data = MemoryUtil.memAlloc(UNIFORM_SIZE);
        uniformBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:shadersky_uniform",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_SIZE);
        ByteBuffer cube = createCube();
        cubeBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:shadersky_cube", GpuBuffer.USAGE_VERTEX, cube);
        MemoryUtil.memFree(cube);
    }

    private static ByteBuffer createCube() {
        float s = 512f;
        float[][] corners = {
                {-s, -s, -s}, {s, -s, -s}, {s, s, -s}, {-s, s, -s},
                {-s, -s, s}, {s, -s, s}, {s, s, s}, {-s, s, s}
        };
        int[][] faces = {
                {0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7}, {1, 5, 6, 2}, {3, 2, 6, 7}, {4, 5, 1, 0}
        };
        ByteBuffer buffer = MemoryUtil.memAlloc(36 * 3 * 4);
        for (int[] q : faces) {
            for (int index : new int[]{q[0], q[1], q[2], q[0], q[2], q[3]}) {
                buffer.putFloat(corners[index][0]).putFloat(corners[index][1]).putFloat(corners[index][2]);
            }
        }
        buffer.flip();
        return buffer;
    }

    public void close() {
        if (uniformBuffer != null) uniformBuffer.close();
        if (cubeBuffer != null) cubeBuffer.close();
        if (data != null) MemoryUtil.memFree(data);
        uniformBuffer = cubeBuffer = null;
        data = null;
    }
}
