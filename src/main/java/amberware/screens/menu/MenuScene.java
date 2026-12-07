package amberware.screens.menu;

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
import java.util.OptionalInt;

public final class MenuScene {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder()
                    .withLocation(Identifier.of("amberware", "pipeline/menu_scene"))
                    .withVertexShader(Identifier.of("amberware", "core/menu_scene"))
                    .withFragmentShader(Identifier.of("amberware", "core/menu_scene"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("SceneData", UniformType.UNIFORM_BUFFER)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final int UNIFORM_SIZE = 4 * 16;

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final Matrix4f IDENTITY = new Matrix4f();

    public record Theme(float glow, float haze, float dust, int keyLight, int fillLight) {
    }

    public static final Theme AMBER = new Theme(1.0f, 1.0f, 1.0f, 0x7C4DFF, 0xB07CFF);
    public static final Theme VOID = new Theme(0.6f, 0.8f, 0.6f, 0x5B34C4, 0x8355E0);
    public static final Theme ORCHID = new Theme(1.25f, 1.1f, 1.2f, 0x8A3FFF, 0xD86BFF);

    public static Theme theme = AMBER;

    private static GpuBuffer uniformBuffer;
    private static GpuBuffer dummyVertexBuffer;
    private static ByteBuffer uniformData;

    private static long lastNanos = -1L;
    private static float time;
    private static float parallax;

    private MenuScene() {
    }

    public static void tick() {
        long now = System.nanoTime();
        float dt = lastNanos < 0 ? 0f : Math.min(0.1f, (now - lastNanos) / 1.0e9f);
        lastNanos = now;
        time = (time + dt) % 100000f;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getWindow() != null && client.mouse != null) {
            float target = (float) (client.mouse.getX() / Math.max(1.0, client.getWindow().getWidth())) - 0.5f;
            parallax += (target - parallax) * Math.min(1f, dt * 3f);
        }
    }

    public static void render(float fade) {
        if (fade <= 0.001f) return;
        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null) return;
        int width = framebuffer.textureWidth;
        int height = framebuffer.textureHeight;
        if (width <= 0 || height <= 0) return;

        if (lastNanos < 0) tick();

        ensureResources();
        writeUniforms(fade, width, height);

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), uniformData);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(IDENTITY, COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        try (RenderPass pass = encoder.createRenderPass(
                () -> "amberware:menu_scene",
                framebuffer.getColorAttachmentView(),
                OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("SceneData", uniformBuffer);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.draw(0, 3);
        }
    }

    private static void writeUniforms(float fade, int width, int height) {
        ByteBuffer b = uniformData;
        b.clear();
        b.putFloat(time).putFloat((float) width / Math.max(1, height)).putFloat(0f).putFloat(fade);
        b.putFloat(theme.glow()).putFloat(theme.haze()).putFloat(theme.dust()).putFloat(parallax);
        putRgb(b, theme.keyLight());
        putRgb(b, theme.fillLight());
        b.flip();
    }

    private static void putRgb(ByteBuffer b, int rgb) {
        b.putFloat(((rgb >> 16) & 0xFF) / 255f)
                .putFloat(((rgb >> 8) & 0xFF) / 255f)
                .putFloat((rgb & 0xFF) / 255f)
                .putFloat(1f);
    }

    private static void ensureResources() {
        if (uniformData == null) {
            uniformData = MemoryUtil.memAlloc(UNIFORM_SIZE);
        }
        if (uniformBuffer == null) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "amberware:menu_scene_uniforms",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    UNIFORM_SIZE);
        }
        if (dummyVertexBuffer == null) {
            ByteBuffer dummy = MemoryUtil.memAlloc(4);
            dummy.putInt(0).flip();
            dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "amberware:menu_scene_dummy", GpuBuffer.USAGE_VERTEX, dummy);
            MemoryUtil.memFree(dummy);
        }
    }

    public static void close() {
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
        lastNanos = -1L;
    }
}
