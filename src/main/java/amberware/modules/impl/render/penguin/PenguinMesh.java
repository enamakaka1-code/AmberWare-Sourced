package amberware.modules.impl.render.penguin;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class PenguinMesh {
    public static final Identifier MESH_ID = Identifier.of("amberware", "fx/penguin/companion_mesh.bin");

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_TEX_COLOR_SNIPPET)
                    .withLocation(Identifier.of("amberware", "pipeline/fx/penguin_mesh"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.TRIANGLES)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(true)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());
    private static final Map<Identifier, RenderLayer> LAYERS = new HashMap<>();

    private record Group(Identifier texture, boolean cloth, float[] vertices) {}

    private final Group[] groups;
    private final float minY, maxY, centerDepth;

    private PenguinMesh(Group[] groups, float minY, float maxY, float centerDepth) {
        this.groups = groups;
        this.minY = minY;
        this.maxY = maxY;
        this.centerDepth = centerDepth;
    }

    public static PenguinMesh load() throws Exception {
        Optional<Resource> res = MinecraftClient.getInstance().getResourceManager().getResource(MESH_ID);
        if (res.isEmpty()) return null;
        try (InputStream in = res.get().getInputStream()) {
            return read(in.readAllBytes());
        }
    }

    private static PenguinMesh read(byte[] bytes) {
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        byte[] magic = new byte[5];
        buf.get(magic);
        if (!"NMSH1".equals(new String(magic, StandardCharsets.US_ASCII))) throw new IllegalArgumentException("Bad mesh magic");
        int count = buf.getInt();
        Group[] groups = new Group[count];
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        float minD = Float.POSITIVE_INFINITY, maxD = Float.NEGATIVE_INFINITY;
        for (int g = 0; g < count; g++) {
            byte[] name = new byte[Short.toUnsignedInt(buf.getShort())];
            buf.get(name);
            String texName = new String(name, StandardCharsets.UTF_8);
            float[] v = new float[buf.getInt() * 8];
            for (int i = 0; i < v.length; i++) v[i] = buf.getFloat();
            for (int i = 0; i < v.length; i += 8) {
                minD = Math.min(minD, v[i + 1]);
                maxD = Math.max(maxD, v[i + 1]);
                minY = Math.min(minY, v[i + 2]);
                maxY = Math.max(maxY, v[i + 2]);
            }
            Identifier tex = Identifier.of("amberware", "fx/penguin/textures/" + texName);
            groups[g] = new Group(tex, texName.contains("cloth"), v);
        }
        return new PenguinMesh(groups, minY, maxY, (minD + maxD) * 0.5f);
    }

    private static RenderLayer layer(Identifier texture) {
        return LAYERS.computeIfAbsent(texture, id -> RenderLayer.of(
                "amberware_fx_penguin_" + id.getPath().replace('/', '_').replace('.', '_'),
                RenderSetup.builder(PIPELINE).texture("Sampler0", id).translucent().expectedBufferSize(1048576).build()));
    }

    public void draw(VertexConsumerProvider.Immediate immediate, Matrix4f matrix, float cycle, float walk) {
        for (Group group : groups) {
            VertexConsumer buffer = immediate.getBuffer(layer(group.texture()));
            float[] v = group.vertices();
            for (int i = 0; i < v.length; i += 8) {
                float sx = v[i], sd = v[i + 1], sy = v[i + 2];
                float x = sx, y = sy - minY, z = -(sd - centerDepth);
                float[] p = foldArms(group.cloth(), sx, sy, x, y, z);
                p = animateWalk(group.cloth(), sx, sy, p[0], p[1], p[2], cycle, walk);
                buffer.vertex(matrix, p[0], p[1], p[2]).color(255, 255, 255, 255).texture(v[i + 3], v[i + 4]);
            }
        }
    }

    private float heightPC(float sy) {
        return (sy - minY) / Math.max(maxY - minY, 1.0E-4f);
    }

    private float[] foldArms(boolean cloth, float sx, float sy, float x, float y, float z) {
        float h = heightPC(sy), ax = Math.abs(sx);
        if (!cloth || ax < 0.16f || h < 0.22f || h > 0.72f) return new float[]{x, y, z};
        float k = smoothStep(0.16f, 0.42f, ax) * band(h, 0.22f, 0.34f, 0.58f, 0.72f) * 0.72f;
        return new float[]{MathHelper.lerp(k, x, Math.signum(sx) * 0.15f), y - 0.015f * k, MathHelper.lerp(k, z, z + 0.08f)};
    }

    private float[] animateWalk(boolean cloth, float sx, float sy, float x, float y, float z, float cycle, float amount) {
        if (amount <= 0f) return new float[]{x, y, z};
        float h = heightPC(sy), ax = Math.abs(sx);
        float side = sx >= 0f ? 1f : -1f;
        float phase = MathHelper.sin(cycle + (side > 0f ? 0f : (float) Math.PI));
        float lift = Math.max(phase, 0f);
        if (cloth && h < 0.2f && ax > 0.025f && ax < 0.22f) {
            float foot = band(h, 0f, 0.03f, 0.16f, 0.22f);
            return new float[]{x + side * 0.01f * lift * foot * amount, y + 0.045f * lift * foot * amount, z + phase * 0.07f * foot * amount};
        }
        if (cloth && h >= 0.22f && h <= 0.62f && ax > 0.16f) {
            float paw = band(h, 0.22f, 0.34f, 0.54f, 0.66f) * smoothStep(0.16f, 0.38f, ax);
            return new float[]{x + side * 0.012f * phase * paw * amount, y + 0.01f * lift * paw * amount, z - phase * 0.035f * paw * amount};
        }
        if (h > 0.18f && h < 0.78f && ax < 0.34f) {
            float body = band(h, 0.18f, 0.36f, 0.62f, 0.78f);
            return new float[]{x + side * 0.002f * phase * body * amount, y, z - Math.abs(phase) * 0.01f * body * amount};
        }
        return new float[]{x, y, z};
    }

    private static float smoothStep(float e0, float e1, float v) {
        float t = MathHelper.clamp((v - e0) / Math.max(e1 - e0, 1.0E-4f), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static float band(float v, float in0, float in1, float out0, float out1) {
        return smoothStep(in0, in1, v) * (1f - smoothStep(out0, out1, v));
    }
}
