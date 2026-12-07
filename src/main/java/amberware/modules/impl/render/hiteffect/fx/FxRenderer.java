package amberware.modules.impl.render.hiteffect.fx;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.util.OptionalDouble;
import java.util.OptionalInt;

public final class FxRenderer {
    public static final VertexFormat VERTEX_FORMAT = VertexFormat.builder()
            .add("Position", VertexFormatElement.POSITION)
            .add("Color", VertexFormatElement.COLOR)
            .add("UV0", VertexFormatElement.UV0)
            .add("UV1", VertexFormatElement.UV1)
            .add("UV2", VertexFormatElement.UV2)
            .build();

    private static final RenderPipeline GLOW = pipeline("hit_fx_glow", BlendFunction.LIGHTNING);
    private static final RenderPipeline SOLID = pipeline("hit_fx_solid", BlendFunction.TRANSLUCENT);

    private static RenderPipeline pipeline(String name, BlendFunction blend) {
        return RenderPipelines.register(
                RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                        .withLocation(Identifier.of("amberware", "pipeline/" + name))
                        .withVertexShader(Identifier.of("amberware", "core/hit_fx"))
                        .withFragmentShader(Identifier.of("amberware", "core/hit_fx"))
                        .withVertexFormat(VERTEX_FORMAT, VertexFormat.DrawMode.TRIANGLES)
                        .withBlend(blend)
                        .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                        .withDepthWrite(false)
                        .withCull(false)
                        .build());
    }

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private GpuBuffer glowBuffer;
    private GpuBuffer solidBuffer;

    public void draw(FxMesh glow, FxMesh solid, Matrix4f modelView) {
        if (glow.vertexCount() == 0 && solid.vertexCount() == 0) return;
        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || !framebuffer.useDepthAttachment || framebuffer.getColorAttachment() == null) return;

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        if (solid.vertexCount() > 0) solidBuffer = upload(encoder, solidBuffer, solid.finish(), "solid");
        if (glow.vertexCount() > 0) glowBuffer = upload(encoder, glowBuffer, glow.finish(), "glow");

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .write(modelView, COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        try (RenderPass pass = encoder.createRenderPass(
                () -> "amberware:hit_fx",
                framebuffer.getColorAttachmentView(),
                OptionalInt.empty(),
                framebuffer.getDepthAttachmentView(),
                OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            if (solid.vertexCount() > 0) {
                pass.setPipeline(SOLID);
                pass.setVertexBuffer(0, solidBuffer);
                pass.draw(0, solid.vertexCount());
            }
            if (glow.vertexCount() > 0) {
                pass.setPipeline(GLOW);
                pass.setVertexBuffer(0, glowBuffer);
                pass.draw(0, glow.vertexCount());
            }
        }
    }

    private static GpuBuffer upload(CommandEncoder encoder, GpuBuffer buffer, ByteBuffer data, String name) {
        int bytes = data.remaining();
        if (buffer == null || buffer.size() < bytes) {
            if (buffer != null) buffer.close();
            long capacity = Math.max(64L * 1024L, Long.highestOneBit(Math.max(1, bytes)) << 1);
            buffer = RenderSystem.getDevice().createBuffer(() -> "amberware:hit_fx_" + name,
                    GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, capacity);
        }
        encoder.writeToBuffer(buffer.slice(0, bytes), data);
        return buffer;
    }
}
