package amberware.modules.impl.render.rain;

import amberware.IMinecraft;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.Random;

public final class RainTextures implements IMinecraft {
    public static final Identifier SHEET = Identifier.of("amberware", "dynamic/rain_sheet");
    private static final int W = 128, H = 256;

    private static final RenderPipeline TEX_BLEND = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POSITION_TEX_COLOR_SNIPPET)
            .withLocation(Identifier.of("amberware", "pipeline/fx/rain_sheet"))
            .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
            .withCull(false)
            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
            .withDepthWrite(false)
            .withBlend(BlendFunction.TRANSLUCENT)
            .build());

    private static RenderLayer sheetLayer;
    private static boolean registered;

    private RainTextures() {}

    public static void registerPipelines() {
    }

    public static RenderLayer sheet() {
        ensureTexture();
        if (sheetLayer == null) {
            sheetLayer = RenderLayer.of("amberware_rain_sheet", RenderSetup.builder(TEX_BLEND)
                    .texture("Sampler0", SHEET, () -> RenderSystem.getSamplerCache().getRepeated(FilterMode.LINEAR))
                    .translucent()
                    .expectedBufferSize(8192)
                    .build());
        }
        return sheetLayer;
    }

    private static void ensureTexture() {
        if (registered) return;
        registered = true;
        mc.getTextureManager().registerTexture(SHEET, new NativeImageBackedTexture(() -> "amberware rain sheet", paint()));
    }

    private static NativeImage paint() {
        float[] alpha = new float[W * H];
        Random rng = new Random(0x5EED_4A1L);
        for (int i = 0; i < 420; i++) {
            float cx = rng.nextFloat() * W;
            int start = rng.nextInt(H);
            int length = 18 + rng.nextInt(70);
            float strength = 0.18f + rng.nextFloat() * 0.6f;
            float width = 0.45f + rng.nextFloat() * 0.5f;
            for (int j = 0; j < length; j++) {
                float t = j / (float) length;
                float a = strength * t * t * (1f - t * t * t * 0.6f);
                int row = (start + j) % H;
                for (int dx = -2; dx <= 2; dx++) {
                    int col = Math.floorMod((int) Math.floor(cx) + dx, W);
                    float d = (col + 0.5f) - cx;
                    d -= Math.round(d / W) * W;
                    float g = (float) Math.exp(-(d * d) / (2f * width * width));
                    int idx = row * W + col;
                    alpha[idx] = Math.min(1f, alpha[idx] + a * g);
                }
            }
        }
        NativeImage img = new NativeImage(W, H, false);
        for (int yy = 0; yy < H; yy++) {
            for (int xx = 0; xx < W; xx++) {
                int a = Math.round(alpha[yy * W + xx] * 255f);
                img.setColorArgb(xx, yy, a << 24 | 0xFFFFFF);
            }
        }
        return img;
    }
}
