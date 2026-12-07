package amberware.modules.impl.render.combatfx;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.util.function.Function;

public final class CombatLayers {
    private CombatLayers() {}

    private static RenderPipeline colour(String name, DrawMode mode, BlendFunction blend, boolean walls) {
        return RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                .withLocation(Identifier.of("amberware", "fx/combat_" + name + (walls ? "_walls" : "")))
                .withVertexFormat(VertexFormats.POSITION_COLOR, mode)
                .withCull(false)
                .withDepthTestFunction(walls ? DepthTestFunction.NO_DEPTH_TEST : DepthTestFunction.LEQUAL_DEPTH_TEST)
                .withDepthWrite(false)
                .withBlend(blend)
                .build());
    }

    private static RenderPipeline textured(String name, BlendFunction blend, boolean walls) {
        return RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                .withLocation(Identifier.of("amberware", "fx/combat_" + name + (walls ? "_walls" : "")))
                .withVertexShader("core/position_tex_color")
                .withFragmentShader("core/position_tex_color")
                .withSampler("Sampler0")
                .withBlend(blend)
                .withDepthTestFunction(walls ? DepthTestFunction.NO_DEPTH_TEST : DepthTestFunction.LEQUAL_DEPTH_TEST)
                .withDepthWrite(false)
                .withCull(false)
                .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
                .build());
    }

    private static RenderLayer layer(String name, RenderPipeline pipeline, int size) {
        return RenderLayer.of("amberware_combat_" + name, RenderSetup.builder(pipeline).translucent().expectedBufferSize(size).build());
    }

    private static final RenderLayer GLOW = layer("glow", colour("glow", DrawMode.QUADS, BlendFunction.LIGHTNING, false), 65536);
    private static final RenderLayer GLOW_WALLS = layer("glow_walls", colour("glow", DrawMode.QUADS, BlendFunction.LIGHTNING, true), 65536);
    private static final RenderLayer SOLID = layer("solid", colour("solid", DrawMode.QUADS, BlendFunction.TRANSLUCENT, false), 32768);
    private static final RenderLayer SOLID_WALLS = layer("solid_walls", colour("solid", DrawMode.QUADS, BlendFunction.TRANSLUCENT, true), 32768);
    private static final RenderLayer LINES = layer("lines", colour("lines", DrawMode.DEBUG_LINES, BlendFunction.LIGHTNING, false), 16384);
    private static final RenderLayer LINES_WALLS = layer("lines_walls", colour("lines", DrawMode.DEBUG_LINES, BlendFunction.LIGHTNING, true), 16384);

    private static final RenderPipeline SPRITE = textured("sprite", BlendFunction.LIGHTNING, false);
    private static final RenderPipeline SPRITE_WALLS = textured("sprite", BlendFunction.LIGHTNING, true);
    private static final RenderPipeline SPRITE_SOLID = textured("sprite_solid", BlendFunction.TRANSLUCENT, false);
    private static final RenderPipeline SPRITE_SOLID_WALLS = textured("sprite_solid", BlendFunction.TRANSLUCENT, true);

    private static Function<Identifier, RenderLayer> sprites(String name, RenderPipeline pipeline) {
        return Util.memoize(texture -> RenderLayer.of("amberware_combat_" + name,
                RenderSetup.builder(pipeline).texture("Sampler0", texture).translucent().expectedBufferSize(8192).build()));
    }

    private static final Function<Identifier, RenderLayer> SPRITES = sprites("sprite", SPRITE);
    private static final Function<Identifier, RenderLayer> SPRITES_WALLS = sprites("sprite_walls", SPRITE_WALLS);
    private static final Function<Identifier, RenderLayer> SPRITES_SOLID = sprites("sprite_solid", SPRITE_SOLID);
    private static final Function<Identifier, RenderLayer> SPRITES_SOLID_WALLS = sprites("sprite_solid_walls", SPRITE_SOLID_WALLS);

    public static RenderLayer glow(boolean walls) {
        return walls ? GLOW_WALLS : GLOW;
    }

    public static RenderLayer solid(boolean walls) {
        return walls ? SOLID_WALLS : SOLID;
    }

    public static RenderLayer lines(boolean walls) {
        return walls ? LINES_WALLS : LINES;
    }

    public static RenderLayer sprite(Identifier texture, boolean walls) {
        return (walls ? SPRITES_WALLS : SPRITES).apply(texture);
    }

    public static RenderLayer spriteSolid(Identifier texture, boolean walls) {
        return (walls ? SPRITES_SOLID_WALLS : SPRITES_SOLID).apply(texture);
    }
}
