package amberware.modules.impl.render.cosmetics;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

public final class CosmeticLayers {
    private CosmeticLayers() {}

    public static final RenderLayer SOFT = layer("soft", BlendFunction.TRANSLUCENT, DepthTestFunction.LEQUAL_DEPTH_TEST,
            DrawMode.TRIANGLES, 65536);
    public static final RenderLayer GLOW = layer("glow", BlendFunction.LIGHTNING, DepthTestFunction.LEQUAL_DEPTH_TEST,
            DrawMode.TRIANGLES, 65536);
    public static final RenderLayer LINES = layer("lines", BlendFunction.TRANSLUCENT, DepthTestFunction.LEQUAL_DEPTH_TEST,
            DrawMode.DEBUG_LINES, 16384);

    public static final RenderLayer SOFT_XRAY = layer("soft_xray", BlendFunction.TRANSLUCENT, DepthTestFunction.NO_DEPTH_TEST,
            DrawMode.TRIANGLES, 32768);
    public static final RenderLayer GLOW_XRAY = layer("glow_xray", BlendFunction.LIGHTNING, DepthTestFunction.NO_DEPTH_TEST,
            DrawMode.TRIANGLES, 32768);

    public static RenderLayer soft(boolean xray) {
        return xray ? SOFT_XRAY : SOFT;
    }

    public static RenderLayer glow(boolean xray) {
        return xray ? GLOW_XRAY : GLOW;
    }

    private static RenderLayer layer(String name, BlendFunction blend, DepthTestFunction depth, DrawMode mode, int size) {
        RenderPipeline pipeline = RenderPipelines.register(
                RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                        .withLocation(Identifier.of("amberware", "pipeline/fx/cosmetic_" + name))
                        .withVertexShader("core/position_color")
                        .withFragmentShader("core/position_color")
                        .withBlend(blend)
                        .withDepthTestFunction(depth)
                        .withDepthWrite(false)
                        .withCull(false)
                        .withVertexFormat(VertexFormats.POSITION_COLOR, mode)
                        .build());
        return RenderLayer.of("amberware_cosmetic_" + name, RenderSetup.builder(pipeline).translucent().expectedBufferSize(size).build());
    }
}
