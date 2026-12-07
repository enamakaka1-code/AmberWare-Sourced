package amberware.modules.impl.render.glassblock;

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
import com.mojang.blaze3d.textures.GpuTextureView;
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

public final class GlassBlockComposite {
    private static final BlendFunction REPLACE = new BlendFunction(SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO);
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/fx/glassblock_composite"))
                    .withVertexShader(Identifier.of("amberware", "core/fx/glassblock_composite"))
                    .withFragmentShader(Identifier.of("amberware", "core/fx/glassblock_composite"))
                    .withVertexFormat(VertexFormats.EMPTY, DrawMode.TRIANGLES)
                    .withUniform("GlassData", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("BlurSampler")
                    .withSampler("MaskSampler")
                    .withBlend(REPLACE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int BUFFER_SIZE = 80;

    public record Look(float saturation, boolean reflect, int tintColor, float tintIntensity, float edgeSoftness,
                       float refraction, float refractionReach, float mist, float mistScale, float mistSpeed,
                       float mistReach, int style, float styleStrength) {}

    public static int styleId(String name) {
        return switch (name) {
            case "Crystal" -> 1;
            case "Liquid" -> 2;
            case "Ice" -> 3;
            default -> 0;
        };
    }

    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer data;

    private void ensureInitialized() {
        if (data != null) return;
        data = MemoryUtil.memAlloc(BUFFER_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4);
        dummy.putInt(0).flip();
        dummyVertexBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:glassblock_dummy_vertex", 32, dummy);
        MemoryUtil.memFree(dummy);
    }

    public void composite(GpuTextureView target, GpuTextureView scene, GpuTextureView blur, GpuTextureView mask,
                          int width, int height, Look look) {
        ensureInitialized();
        write(width, height, look);
        int size = data.remaining();
        if (uniformBuffer == null || uniformBuffer.size() < size) {
            if (uniformBuffer != null) uniformBuffer.close();
            uniformBuffer = RenderSystem.getDevice().createBuffer(() -> "amberware:glassblock_uniform", 136, size);
        }
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), data);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        try (RenderPass pass = encoder.createRenderPass(() -> "amberware:glassblock_composite", target, OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            pass.bindTexture("SceneSampler", scene, linear);
            pass.bindTexture("BlurSampler", blur, linear);
            pass.bindTexture("MaskSampler", mask, linear);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("GlassData", uniformBuffer);
            pass.draw(0, 6);
        }
    }

    private void write(int width, int height, Look l) {
        data.clear();
        data.putFloat(width).putFloat(height).putFloat(l.saturation()).putFloat(l.reflect() ? 1f : 0f);
        int c = l.tintColor();
        data.putFloat((c >> 16 & 0xFF) / 255f).putFloat((c >> 8 & 0xFF) / 255f).putFloat((c & 0xFF) / 255f).putFloat((c >>> 24) / 255f);
        data.putFloat(l.tintIntensity()).putFloat(l.styleStrength()).putFloat(l.edgeSoftness()).putFloat(l.style());
        float time = (System.currentTimeMillis() % 100000L) / 1000f;
        data.putFloat(time).putFloat(l.refraction()).putFloat(l.refractionReach()).putFloat(0f);
        data.putFloat(l.mist()).putFloat(l.mistScale()).putFloat(l.mistSpeed()).putFloat(l.mistReach());
        data.flip();
    }

    public void close() {
        if (uniformBuffer != null) uniformBuffer.close();
        if (dummyVertexBuffer != null) dummyVertexBuffer.close();
        if (data != null) MemoryUtil.memFree(data);
        uniformBuffer = null;
        dummyVertexBuffer = null;
        data = null;
    }
}
