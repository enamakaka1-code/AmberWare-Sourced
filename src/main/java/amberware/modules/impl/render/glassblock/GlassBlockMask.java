package amberware.modules.impl.render.glassblock;

import amberware.util.render.fx.FxBuffers;import amberware.events.impl.WorldRenderEvent;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.List;

public final class GlassBlockMask {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/fx/glassblock_mask"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build()
    );
    private static final RenderLayer LAYER = RenderLayer.of("amberware_glassblock_mask",
            RenderSetup.builder(PIPELINE).expectedBufferSize(4096).build());

    private final BufferAllocator allocator = new BufferAllocator(16384);

    public void draw(WorldRenderEvent e, Vec3d origin, List<Box> boxes, float alpha) {
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        VertexConsumer buffer = immediate.getBuffer(LAYER);
        Matrix4f matrix = e.getStack().peek().getPositionMatrix();
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        int color = (int) (255f * alpha) << 24 | 0xFFFFFF;
        for (Box box : boxes) {
            float x0 = (float) (origin.x + box.minX - cam.x), y0 = (float) (origin.y + box.minY - cam.y), z0 = (float) (origin.z + box.minZ - cam.z);
            float x1 = (float) (origin.x + box.maxX - cam.x), y1 = (float) (origin.y + box.maxY - cam.y), z1 = (float) (origin.z + box.maxZ - cam.z);
            float[][] faces = {
                    {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1},
                    {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
                    {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1},
                    {x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0},
                    {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0},
                    {x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1}};
            for (float[] f : faces) {
                for (int v = 0; v < 4; v++) buffer.vertex(matrix, f[v * 3], f[v * 3 + 1], f[v * 3 + 2]).color(color);
            }
        }
        immediate.draw();
    }
}
