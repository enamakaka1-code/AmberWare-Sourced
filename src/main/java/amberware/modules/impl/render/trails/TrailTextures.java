package amberware.modules.impl.render.trails;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

public final class TrailTextures {
    public static final Identifier GLOW = Identifier.of("amberware", "textures/fx/shared/glow.png");

    private static final int[] GROUP_SIZES = {11, 23, 32, 16, 32};
    private static final List<Identifier> SINGLE = new ArrayList<>();
    private static final List<List<Identifier>> GROUPS = new ArrayList<>();

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_TEX_COLOR_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/fx/trails_dash"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.LIGHTNING)
                    .build());

    private static final Function<Identifier, RenderLayer> LAYER = Util.memoize(tex -> RenderLayer.of(
            "amberware_fx_trails_dash",
            RenderSetup.builder(PIPELINE).texture("Sampler0", tex).translucent().expectedBufferSize(1536).build()));

    static {
        for (int i = 1; i <= 21; i++) {
            SINGLE.add(Identifier.of("amberware", "textures/fx/trails/dashcubic" + i + ".png"));
        }
        for (int g = 1; g <= GROUP_SIZES.length; g++) {
            List<Identifier> frames = new ArrayList<>();
            for (int f = 1; f <= GROUP_SIZES[g - 1]; f++) {
                frames.add(Identifier.of("amberware", "textures/fx/trails/group_dashs/group" + g + "/dashcubic" + f + ".png"));
            }
            GROUPS.add(frames);
        }
    }

    private TrailTextures() {}

    public static RenderLayer layer(Identifier texture) {
        return LAYER.apply(texture);
    }

    public static Sprite pick(Random rng, int lifeMs) {
        if (rng.nextInt(100) > 40) return new Sprite(GROUPS.get(rng.nextInt(GROUPS.size())), lifeMs > 0);
        return new Sprite(List.of(SINGLE.get(rng.nextInt(SINGLE.size()))), false);
    }

    public static final class Sprite {
        private final List<Identifier> frames;
        private final boolean animated;
        private final long spawn = System.currentTimeMillis();

        Sprite(List<Identifier> frames, boolean animated) {
            this.frames = frames;
            this.animated = animated;
        }

        public Identifier frame(long now) {
            if (frames.isEmpty()) return null;
            if (!animated || frames.size() == 1) return frames.get(0);
            return frames.get((int) ((now - spawn) / 80L % frames.size()));
        }
    }
}
