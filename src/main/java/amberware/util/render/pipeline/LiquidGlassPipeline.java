package amberware.util.render.pipeline;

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
import net.minecraft.client.MinecraftClient;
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
import java.util.OptionalDouble;
import java.util.OptionalInt;

public final class LiquidGlassPipeline {
    public static final LiquidGlassPipeline INSTANCE = new LiquidGlassPipeline();

    private static final float FIXED_GUI_SCALE = 2.0f;
    private static final int BUFFER_SIZE = 128;
    private static final int UNIFORM_SIZE = 6 * 16;

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/liquid_glass"))
                    .withVertexShader(Identifier.of("amberware", "core/liquid_glass"))
                    .withFragmentShader(Identifier.of("amberware", "core/liquid_glass"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("GlassData", UniformType.UNIFORM_BUFFER)
                    .withSampler("Sampler0")
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f(0, 0, 0);
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    public record Look(float blur, float refraction, float edgeWidth, float chromatic, float rim, float saturation,
                       int tint, float opacity) {
        public Look withOpacity(float value) {
            return new Look(blur, refraction, edgeWidth, chromatic, rim, saturation, tint, value);
        }
    }

    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer data;
    private GpuTexture copyTexture;
    private GpuTextureView copyTextureView;
    private int copyWidth, copyHeight;

    private LiquidGlassPipeline() {
    }

    public void draw(float x, float y, float width, float height, float radius, Look look) {
        draw(x, y, width, height, new float[]{radius, radius, radius, radius}, look);
    }

    public void draw(float x, float y, float width, float height, float[] radii, Look look) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getFramebuffer() == null || client.getFramebuffer().getColorAttachment() == null) return;
        if (width <= 0 || height <= 0 || look.opacity() <= 0.001f) return;

        if (data == null) {
            data = MemoryUtil.memAlloc(BUFFER_SIZE);
            ByteBuffer dummy = MemoryUtil.memAlloc(4);
            dummy.putInt(0).flip();
            dummyVertexBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:liquid_glass_dummy", GpuBuffer.USAGE_VERTEX, dummy);
            MemoryUtil.memFree(dummy);
        }

        int fbWidth = client.getFramebuffer().textureWidth;
        int fbHeight = client.getFramebuffer().textureHeight;
        ensureCopyTexture(fbWidth, fbHeight);

        float screenWidth = (float) Math.ceil(client.getWindow().getFramebufferWidth() / FIXED_GUI_SCALE);
        float screenHeight = (float) Math.ceil(client.getWindow().getFramebufferHeight() / FIXED_GUI_SCALE);

        data.clear();
        data.putFloat(x).putFloat(y).putFloat(width).putFloat(height);
        data.putFloat(screenWidth).putFloat(screenHeight).putFloat(FIXED_GUI_SCALE).putFloat(look.blur());
        data.putFloat(fbWidth).putFloat(fbHeight).putFloat(look.refraction()).putFloat(look.chromatic());
        data.putFloat(radii[0]).putFloat(radii[1]).putFloat(radii[2]).putFloat(radii[3]);
        int tint = look.tint();
        data.putFloat(((tint >> 16) & 0xFF) / 255f).putFloat(((tint >> 8) & 0xFF) / 255f)
                .putFloat((tint & 0xFF) / 255f).putFloat(((tint >>> 24) & 0xFF) / 255f);
        data.putFloat(look.saturation()).putFloat(look.rim()).putFloat(look.edgeWidth()).putFloat(look.opacity());
        data.flip();

        if (uniformBuffer == null) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:liquid_glass_uniform",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_SIZE);
        }

        float margin = look.blur() + look.refraction() * FIXED_GUI_SCALE * 1.5f + 4f;
        int left = clamp((int) Math.floor(x * FIXED_GUI_SCALE - margin), fbWidth);
        int right = clamp((int) Math.ceil((x + width) * FIXED_GUI_SCALE + margin), fbWidth);
        int top = clamp((int) Math.floor(y * FIXED_GUI_SCALE - margin), fbHeight);
        int bottom = clamp((int) Math.ceil((y + height) * FIXED_GUI_SCALE + margin), fbHeight);
        int glBottom = fbHeight - bottom;
        if (right <= left || bottom <= top) return;

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(client.getFramebuffer().getColorAttachment(), copyTexture, 0,
                left, glBottom, left, glBottom, right - left, bottom - top);
        encoder.writeToBuffer(uniformBuffer.slice(), data);

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);

        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:liquid_glass",
                client.getFramebuffer().getColorAttachmentView(), OptionalInt.empty(),
                client.getFramebuffer().getDepthAttachmentView(), OptionalDouble.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("Sampler0", copyTextureView, sampler);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("GlassData", uniformBuffer);
            pass.draw(0, 6);
        }
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(max, value));
    }

    private void ensureCopyTexture(int width, int height) {
        if (copyTexture != null && copyWidth == width && copyHeight == height) return;
        if (copyTextureView != null) copyTextureView.close();
        if (copyTexture != null) copyTexture.close();
        copyTexture = RenderSystem.getDevice().createTexture(() -> "amberware:liquid_glass_copy",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, width, height, 1, 1);
        copyTextureView = RenderSystem.getDevice().createTextureView(copyTexture);
        copyWidth = width;
        copyHeight = height;
    }
}
