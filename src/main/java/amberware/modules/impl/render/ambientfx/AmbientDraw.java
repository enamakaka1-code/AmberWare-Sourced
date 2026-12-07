package amberware.modules.impl.render.ambientfx;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

public final class AmbientDraw {
    public static final Identifier GLOW = Identifier.of("amberware", "textures/fx/shared/glow.png");
    public static final Identifier CIRCLE = Identifier.of("amberware", "textures/fx/shared/circle.png");
    public static final Identifier STAR = Identifier.of("amberware", "textures/fx/ambient/star.png");
    public static final Identifier SPARKLE = Identifier.of("amberware", "textures/fx/ambient/sparkle.png");

    private static final RenderPipeline TEX_ADD = pipeline("tex_add", RenderPipelines.POSITION_TEX_COLOR_SNIPPET,
            VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS, DepthTestFunction.LEQUAL_DEPTH_TEST, BlendFunction.LIGHTNING, false);
    private static final RenderPipeline TEX_ADD_XRAY = pipeline("tex_add_xray", RenderPipelines.POSITION_TEX_COLOR_SNIPPET,
            VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS, DepthTestFunction.NO_DEPTH_TEST, BlendFunction.LIGHTNING, false);
    private static final RenderPipeline COLOR_ADD = pipeline("color_add", RenderPipelines.POSITION_COLOR_SNIPPET,
            VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS, DepthTestFunction.LEQUAL_DEPTH_TEST, BlendFunction.LIGHTNING, false);
    private static final RenderPipeline COLOR_ADD_XRAY = pipeline("color_add_xray", RenderPipelines.POSITION_COLOR_SNIPPET,
            VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS, DepthTestFunction.NO_DEPTH_TEST, BlendFunction.LIGHTNING, false);
    private static final RenderPipeline LINES_ADD = pipeline("lines_add", RenderPipelines.POSITION_COLOR_SNIPPET,
            VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.DEBUG_LINES, DepthTestFunction.LEQUAL_DEPTH_TEST, BlendFunction.LIGHTNING, false);
    private static final RenderPipeline LINES_ADD_XRAY = pipeline("lines_add_xray", RenderPipelines.POSITION_COLOR_SNIPPET,
            VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.DEBUG_LINES, DepthTestFunction.NO_DEPTH_TEST, BlendFunction.LIGHTNING, false);
    private static final RenderPipeline COLOR_BLEND = pipeline("color_blend", RenderPipelines.POSITION_COLOR_SNIPPET,
            VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS, DepthTestFunction.LEQUAL_DEPTH_TEST, BlendFunction.TRANSLUCENT, false);
    private static final RenderPipeline COLOR_SOLID = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
            .withLocation(Identifier.of("amberware", "pipeline/fx/ambient_color_solid"))
            .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
            .withCull(false).withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST).withDepthWrite(true).build());

    private static final RenderLayer COLOR_LAYER = colorLayer("color_add", COLOR_ADD);
    private static final RenderLayer COLOR_LAYER_XRAY = colorLayer("color_add_xray", COLOR_ADD_XRAY);
    private static final RenderLayer LINE_LAYER = colorLayer("lines_add", LINES_ADD);
    private static final RenderLayer LINE_LAYER_XRAY = colorLayer("lines_add_xray", LINES_ADD_XRAY);
    private static final RenderLayer BLEND_LAYER = colorLayer("color_blend", COLOR_BLEND, 1 << 22);
    private static final RenderLayer SOLID_LAYER = colorLayer("color_solid", COLOR_SOLID);
    private static final Map<String, RenderLayer> TEX_LAYERS = new HashMap<>();

    private AmbientDraw() {}

    private static RenderPipeline pipeline(String name, RenderPipeline.Snippet snippet, com.mojang.blaze3d.vertex.VertexFormat format,
                                           VertexFormat.DrawMode mode, DepthTestFunction depth, BlendFunction blend, boolean depthWrite) {
        return RenderPipelines.register(RenderPipeline.builder(snippet)
                .withLocation(Identifier.of("amberware", "pipeline/fx/ambient_" + name))
                .withVertexFormat(format, mode)
                .withCull(false).withDepthTestFunction(depth).withDepthWrite(depthWrite)
                .withBlend(blend).build());
    }

    private static RenderLayer colorLayer(String name, RenderPipeline pipeline) {
        return colorLayer(name, pipeline, 16384);
    }

    private static RenderLayer colorLayer(String name, RenderPipeline pipeline, int bufferSize) {
        return RenderLayer.of("amberware_ambient_" + name, RenderSetup.builder(pipeline).expectedBufferSize(bufferSize).build());
    }

    public static RenderLayer tex(Identifier texture, boolean xray) {
        String key = texture + (xray ? "#xray" : "");
        return TEX_LAYERS.computeIfAbsent(key, k -> RenderLayer.of("amberware_ambient_tex",
                RenderSetup.builder(xray ? TEX_ADD_XRAY : TEX_ADD).texture("Sampler0", texture).translucent()
                        .expectedBufferSize(16384).build()));
    }

    public static RenderLayer tex(Identifier texture) {
        return tex(texture, false);
    }

    public static RenderLayer color(boolean xray) {
        return xray ? COLOR_LAYER_XRAY : COLOR_LAYER;
    }

    public static RenderLayer lines(boolean xray) {
        return xray ? LINE_LAYER_XRAY : LINE_LAYER;
    }

    public static RenderLayer blended() {
        return BLEND_LAYER;
    }

    public static RenderLayer solid() {
        return SOLID_LAYER;
    }

    public static void vertex(VertexConsumer b, Matrix4f m, float x, float y, float z, int c) {
        b.vertex(tx(m, x, y, z), ty(m, x, y, z), tz(m, x, y, z)).color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, c >>> 24);
    }

    private static void texVertex(VertexConsumer b, Matrix4f m, float x, float y, float z, float u, float v, int c) {
        b.vertex(tx(m, x, y, z), ty(m, x, y, z), tz(m, x, y, z)).texture(u, v).color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, c >>> 24);
    }

    private static float tx(Matrix4f m, float x, float y, float z) {
        return m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
    }

    private static float ty(Matrix4f m, float x, float y, float z) {
        return m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
    }

    private static float tz(Matrix4f m, float x, float y, float z) {
        return m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
    }

    public static void sprite(VertexConsumer b, Matrix4f m, float x, float y, float z, Vector3f right, Vector3f up, float h, int c) {
        if ((c >>> 24) == 0 || h <= 0f) return;
        float rx = right.x * h, ry = right.y * h, rz = right.z * h, ux = up.x * h, uy = up.y * h, uz = up.z * h;
        texVertex(b, m, x - rx - ux, y - ry - uy, z - rz - uz, 0f, 1f, c);
        texVertex(b, m, x + rx - ux, y + ry - uy, z + rz - uz, 1f, 1f, c);
        texVertex(b, m, x + rx + ux, y + ry + uy, z + rz + uz, 1f, 0f, c);
        texVertex(b, m, x - rx + ux, y - ry + uy, z - rz + uz, 0f, 0f, c);
    }

    public static void spriteRolled(VertexConsumer b, Matrix4f m, float x, float y, float z, Vector3f right, Vector3f up, float h, float roll, int c) {
        float cos = (float) Math.cos(roll), sin = (float) Math.sin(roll);
        Vector3f r = new Vector3f(right).mul(cos).add(new Vector3f(up).mul(sin));
        Vector3f u = new Vector3f(up).mul(cos).sub(new Vector3f(right).mul(sin));
        sprite(b, m, x, y, z, r, u, h, c);
    }

    public static void dot(VertexConsumer b, Matrix4f m, float x, float y, float z, Vector3f right, Vector3f up, float h, int c) {
        if ((c >>> 24) == 0 || h <= 0f) return;
        float rx = right.x * h, ry = right.y * h, rz = right.z * h, ux = up.x * h, uy = up.y * h, uz = up.z * h;
        vertex(b, m, x - rx - ux, y - ry - uy, z - rz - uz, c);
        vertex(b, m, x + rx - ux, y + ry - uy, z + rz - uz, c);
        vertex(b, m, x + rx + ux, y + ry + uy, z + rz + uz, c);
        vertex(b, m, x - rx + ux, y - ry + uy, z - rz + uz, c);
    }

    public static void ribbon(VertexConsumer b, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz,
                              float wa, float wb, int ca, int cb) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float mx = (ax + bx) * 0.5f, my = (ay + by) * 0.5f, mz = (az + bz) * 0.5f;
        float sx = my * dz - mz * dy, sy = mz * dx - mx * dz, sz = mx * dy - my * dx;
        float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1.0E-6f) return;
        sx /= len;
        sy /= len;
        sz /= len;
        vertex(b, m, ax - sx * wa, ay - sy * wa, az - sz * wa, ca);
        vertex(b, m, ax + sx * wa, ay + sy * wa, az + sz * wa, ca);
        vertex(b, m, bx + sx * wb, by + sy * wb, bz + sz * wb, cb);
        vertex(b, m, bx - sx * wb, by - sy * wb, bz - sz * wb, cb);
    }

    public static void ground(VertexConsumer b, Matrix4f m, float x, float y, float z, float halfWidth, float halfLength, float yaw, int c) {
        if ((c >>> 24) == 0) return;
        float cos = (float) Math.cos(yaw), sin = (float) Math.sin(yaw);
        float wx = cos * halfWidth, wz = sin * halfWidth, lx = -sin * halfLength, lz = cos * halfLength;
        texVertex(b, m, x - wx - lx, y, z - wz - lz, 0f, 1f, c);
        texVertex(b, m, x + wx - lx, y, z + wz - lz, 1f, 1f, c);
        texVertex(b, m, x + wx + lx, y, z + wz + lz, 1f, 0f, c);
        texVertex(b, m, x - wx + lx, y, z - wz + lz, 0f, 0f, c);
    }

    public static void ring(VertexConsumer b, Matrix4f m, float x, float y, float z, float radius, float width, int segments,
                            int inner, int outer) {
        float r0 = Math.max(0f, radius - width * 0.5f), r1 = radius + width * 0.5f;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2 * i / segments, a1 = Math.PI * 2 * (i + 1) / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            vertex(b, m, x + c0 * r0, y, z + s0 * r0, inner);
            vertex(b, m, x + c0 * r1, y, z + s0 * r1, outer);
            vertex(b, m, x + c1 * r1, y, z + s1 * r1, outer);
            vertex(b, m, x + c1 * r0, y, z + s1 * r0, inner);
        }
    }

    public static void line(VertexConsumer b, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, int c1, int c2) {
        if ((c1 >>> 24) == 0 && (c2 >>> 24) == 0) return;
        vertex(b, m, x1, y1, z1, c1);
        vertex(b, m, x2, y2, z2, c2);
    }

    public static int alpha(int c, float a) {
        return c & 0xFFFFFF | Math.max(0, Math.min(255, Math.round(a))) << 24;
    }

    public static int fade(int c, float k) {
        return alpha(c, (c >>> 24) * Math.max(0f, Math.min(1f, k)));
    }

    public static int whiten(int c, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, bl = c & 0xFF;
        r += Math.round((255 - r) * t);
        g += Math.round((255 - g) * t);
        bl += Math.round((255 - bl) * t);
        return c & 0xFF000000 | r << 16 | g << 8 | bl;
    }
}
