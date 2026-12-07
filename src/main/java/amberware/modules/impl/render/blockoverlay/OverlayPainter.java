package amberware.modules.impl.render.blockoverlay;

import amberware.util.render.fx.FxBuffers;import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.BlockOverlay;
import amberware.modules.impl.render.cosmetics.CosmeticLayers;
import amberware.modules.impl.render.cosmetics.LookedBlock;
import amberware.modules.impl.render.cosmetics.Mesh;
import amberware.util.render.fx.FxColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

public final class OverlayPainter {
    private final BlockOverlay overlay;
    private final BufferAllocator allocator = new BufferAllocator(65536);
    private float breaking;
    private long lastFrame;

    public OverlayPainter(BlockOverlay overlay) {
        this.overlay = overlay;
    }

    public void paint(WorldRenderEvent e, LookedBlock looked, float alpha) {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        float time = (now % 1_000_000_000_000L) / 1e9f;

        float target = 0f;
        BlockPos current = looked.current();
        if (mc.interactionManager != null && current != null && mc.interactionManager.isBreakingBlock()) {
            target = Math.max(0, mc.interactionManager.getBlockBreakingProgress() + 1) / 10f;
        }
        breaking += (target - breaking) * (1f - (float) Math.exp(-dt * (target > breaking ? 14f : 6f)));

        float pulse = overlay.pulse.isValue() ? 0.82f + 0.18f * MathHelper.sin(time * 3f) : 1f;
        float edgeA = overlay.edgeOpacity.getValue() * alpha * pulse;
        float fillA = overlay.fillOpacity.getValue() * alpha;
        float width = overlay.thickness.getValue();
        boolean xray = overlay.throughWalls.isValue();
        String style = overlay.style.getSelected();

        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        Vec3d o = looked.origin();
        float grow = overlay.expand.getValue();
        Matrix4f matrix = e.getStack().peek().getPositionMatrix();
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        Mesh soft = new Mesh(immediate.getBuffer(CosmeticLayers.soft(xray)), matrix);

        for (Box b : looked.boxes()) {
            float x0 = (float) (o.x + b.minX - cam.x - grow), y0 = (float) (o.y + b.minY - cam.y - grow), z0 = (float) (o.z + b.minZ - cam.z - grow);
            float x1 = (float) (o.x + b.maxX - cam.x + grow), y1 = (float) (o.y + b.maxY - cam.y + grow), z1 = (float) (o.z + b.maxZ - cam.z + grow);
            switch (style) {
                case "Animated fill" -> {
                    faces(soft, x0, y0, z0, x1, y1, z1, col(0, fillA * (1.3f + 0.7f * MathHelper.sin(time * 2.2f))), col(180, fillA * 0.4f));
                    edges(soft, x0, y0, z0, x1, y1, z1, width, edgeA);
                }
                case "Corner brackets" -> brackets(soft, x0, y0, z0, x1, y1, z1, width, edgeA);
                case "Breaking progress" -> {
                    faces(soft, x0, y0, z0, x1, y1, z1, col(0, fillA * 0.5f), col(0, fillA * 0.5f));
                    edges(soft, x0, y0, z0, x1, y1, z1, width, edgeA);
                }
                default -> {
                    if (fillA > 0.002f) faces(soft, x0, y0, z0, x1, y1, z1, col(0, fillA), col(180, fillA * 0.6f));
                    edges(soft, x0, y0, z0, x1, y1, z1, width, edgeA);
                }
            }
            if (breaking > 0.01f && (style.equals("Breaking progress") || overlay.breakingFill.isValue())) {
                float top = y0 + (y1 - y0) * breaking;
                int c = FxColor.replAlpha(FxColor.overCol(overlay.color.first.getColor() | 0xFF000000,
                        overlay.color.second.getColor() | 0xFF000000, breaking), Math.min(1f, 0.25f + 0.3f * breaking) * alpha);
                faces(soft, x0 + 0.001f, y0 + 0.001f, z0 + 0.001f, x1 - 0.001f, top, z1 - 0.001f, c, c);
            }
        }
        immediate.draw();

        if (overlay.glow.isValue() || style.equals("Animated fill")) {
            Mesh glow = new Mesh(immediate.getBuffer(CosmeticLayers.glow(xray)), matrix);
            float glowA = alpha * pulse;
            for (Box b : looked.boxes()) {
                float x0 = (float) (o.x + b.minX - cam.x - grow), y0 = (float) (o.y + b.minY - cam.y - grow), z0 = (float) (o.z + b.minZ - cam.z - grow);
                float x1 = (float) (o.x + b.maxX - cam.x + grow), y1 = (float) (o.y + b.maxY - cam.y + grow), z1 = (float) (o.z + b.maxZ - cam.z + grow);
                if (overlay.glow.isValue()) {
                    float gw = width * overlay.glowSize.getValue();
                    if (style.equals("Corner brackets")) brackets(glow, x0, y0, z0, x1, y1, z1, gw, 0.22f * glowA);
                    else edges(glow, x0, y0, z0, x1, y1, z1, gw, 0.22f * glowA);
                }
                if (style.equals("Animated fill")) scanBand(glow, x0, y0, z0, x1, y1, z1, time, 0.5f * glowA);
            }
            immediate.draw();
        }
    }

    private int col(int index, float alpha) {
        return FxColor.replAlpha(overlay.color.get(index), MathHelper.clamp(alpha, 0f, 1f));
    }

    private void edges(Mesh m, float x0, float y0, float z0, float x1, float y1, float z1, float w, float a) {
        float[][] c = corners(x0, y0, z0, x1, y1, z1);
        int[][] e = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int i = 0; i < e.length; i++) {
            float[] p = c[e[i][0]], q = c[e[i][1]];
            m.beam(p[0], p[1], p[2], q[0], q[1], q[2], w, col(e[i][0] * 45, a), col(e[i][1] * 45, a));
        }
    }

    private void brackets(Mesh m, float x0, float y0, float z0, float x1, float y1, float z1, float w, float a) {
        float[][] c = corners(x0, y0, z0, x1, y1, z1);
        float len = overlay.bracketLength.getValue();
        float lx = (x1 - x0) * len, ly = (y1 - y0) * len, lz = (z1 - z0) * len;
        for (int i = 0; i < 8; i++) {
            float[] p = c[i];
            float sx = p[0] == x0 ? 1 : -1, sy = p[1] == y0 ? 1 : -1, sz = p[2] == z0 ? 1 : -1;
            int ca = col(i * 45, a), cb = col(i * 45, a * 0.15f);
            m.beam(p[0], p[1], p[2], p[0] + sx * lx, p[1], p[2], w, ca, cb);
            m.beam(p[0], p[1], p[2], p[0], p[1] + sy * ly, p[2], w, ca, cb);
            m.beam(p[0], p[1], p[2], p[0], p[1], p[2] + sz * lz, w, ca, cb);
        }
    }

    private static void faces(Mesh m, float x0, float y0, float z0, float x1, float y1, float z1, int low, int high) {
        m.quad(x0, y0, z0, low, x1, y0, z0, low, x1, y0, z1, low, x0, y0, z1, low);
        m.quad(x0, y1, z0, high, x0, y1, z1, high, x1, y1, z1, high, x1, y1, z0, high);
        m.quad(x0, y0, z0, low, x0, y1, z0, high, x1, y1, z0, high, x1, y0, z0, low);
        m.quad(x0, y0, z1, low, x1, y0, z1, low, x1, y1, z1, high, x0, y1, z1, high);
        m.quad(x0, y0, z0, low, x0, y0, z1, low, x0, y1, z1, high, x0, y1, z0, high);
        m.quad(x1, y0, z0, low, x1, y1, z0, high, x1, y1, z1, high, x1, y0, z1, low);
    }

    private void scanBand(Mesh m, float x0, float y0, float z0, float x1, float y1, float z1, float time, float a) {
        float h = y1 - y0;
        float center = y0 + h * fract(time * 0.55f);
        float half = h * 0.12f;
        float lo = Math.max(y0, center - half), hi = Math.min(y1, center + half);
        if (hi <= lo) return;
        int c = col(90, a), edge = col(90, 0f);
        float mid = (lo + hi) * 0.5f;
        float[][] ring = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
        for (int i = 0; i < 4; i++) {
            float[] p = ring[i], q = ring[(i + 1) % 4];
            m.quad(p[0], lo, p[1], edge, q[0], lo, q[1], edge, q[0], mid, q[1], c, p[0], mid, p[1], c);
            m.quad(p[0], mid, p[1], c, q[0], mid, q[1], c, q[0], hi, q[1], edge, p[0], hi, p[1], edge);
        }
    }

    private static float[][] corners(float x0, float y0, float z0, float x1, float y1, float z1) {
        return new float[][]{{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1},
                {x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}};
    }

    private static float fract(float v) {
        return v - (float) Math.floor(v);
    }
}
