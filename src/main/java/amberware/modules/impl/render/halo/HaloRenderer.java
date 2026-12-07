package amberware.modules.impl.render.halo;

import amberware.modules.impl.render.Halo;
import amberware.modules.impl.render.cosmetics.CosmeticLayers;
import amberware.modules.impl.render.cosmetics.Mesh;
import amberware.util.render.fx.FxColor;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

public final class HaloRenderer {
    private final Halo halo;

    public HaloRenderer(Halo halo) {
        this.halo = halo;
    }

    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state,
                       PlayerEntityModel model, float fade) {
        float time = (System.nanoTime() % 1_000_000_000_000L) / 1e9f;
        float pulse = halo.pulse.isValue() ? 0.8f + 0.2f * MathHelper.sin(time * 2.4f + state.id) : 1f;
        float alpha = halo.opacity.getValue() * fade * pulse;
        float glowAlpha = fade * pulse;

        matrices.push();
        model.head.applyTransform(matrices);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180f));
        matrices.translate(0f, 0.5f, 0f);

        if (halo.style.isSelected("Horns")) {
            horns(matrices, queue, alpha, glowAlpha, time);
        } else {
            float bob = MathHelper.sin(time * halo.bobSpeed.getValue() * MathHelper.TAU * 0.5f + state.id) * halo.bob.getValue();
            matrices.translate(0f, halo.lift.getValue() + bob, 0f);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(halo.tilt.getValue()));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((time * halo.spinSpeed.getValue()) % 360f));
            switch (halo.style.getSelected()) {
                case "Thorn crown" -> thorns(matrices, queue, alpha, glowAlpha, time);
                case "Star crown" -> starCrown(matrices, queue, alpha, glowAlpha, time);
                default -> ring(matrices, queue, alpha, glowAlpha);
            }
        }
        matrices.pop();
    }

    private int col(int index, float alpha) {
        return FxColor.replAlpha(halo.color.get(index), MathHelper.clamp(alpha, 0f, 1f));
    }

    private void ring(MatrixStack matrices, OrderedRenderCommandQueue queue, float alpha, float glowAlpha) {
        int seg = halo.segments();
        float r = halo.size.getValue();
        float t = halo.thickness.getValue();
        queue.submitCustom(matrices, CosmeticLayers.SOFT, (entry, vc) -> {
            Mesh m = new Mesh(vc, entry);
            m.ring(0f, r - t, r + t, seg, 0f, i -> col(i * 360 / seg, alpha), i -> col(i * 360 / seg + 40, alpha));
            wall(m, r + t, -t * 0.6f, t * 0.6f, seg, alpha);
            wall(m, r - t, -t * 0.6f, t * 0.6f, seg, alpha);
        });
        if (halo.glow.isValue()) glowBands(matrices, queue, r, t, seg, glowAlpha);
    }

    private void wall(Mesh m, float radius, float y0, float y1, int seg, float alpha) {
        for (int i = 0; i < seg; i++) {
            float a0 = i * MathHelper.TAU / seg, a1 = (i + 1) * MathHelper.TAU / seg;
            float x0 = MathHelper.cos(a0) * radius, z0 = MathHelper.sin(a0) * radius;
            float x1 = MathHelper.cos(a1) * radius, z1 = MathHelper.sin(a1) * radius;
            int c0 = col(i * 360 / seg, alpha * 0.8f), c1 = col((i + 1) * 360 / seg, alpha * 0.8f);
            m.quad(x0, y0, z0, c0, x1, y0, z1, c1, x1, y1, z1, c1, x0, y1, z0, c0);
        }
    }

    private void glowBands(MatrixStack matrices, OrderedRenderCommandQueue queue, float r, float t, int seg, float glowAlpha) {
        float g = halo.glowSize.getValue();
        queue.submitCustom(matrices, CosmeticLayers.GLOW, (entry, vc) -> {
            Mesh m = new Mesh(vc, entry);
            m.ring(0f, r + t, r + t + g, seg, 0f, i -> col(i * 360 / seg, 0.55f * glowAlpha), i -> col(i * 360 / seg, 0f));
            m.ring(0f, Math.max(0f, r - t - g), r - t, seg, 0f, i -> col(i * 360 / seg, 0f), i -> col(i * 360 / seg, 0.45f * glowAlpha));
        });
    }

    private void thorns(MatrixStack matrices, OrderedRenderCommandQueue queue, float alpha, float glowAlpha, float time) {
        int seg = halo.segments();
        float r = halo.size.getValue();
        float t = halo.thickness.getValue();
        queue.submitCustom(matrices, CosmeticLayers.SOFT, (entry, vc) -> {
            Mesh m = new Mesh(vc, entry);
            for (int vine = 0; vine < 2; vine++) {
                float phase = vine * MathHelper.PI;
                for (int i = 0; i < seg; i++) {
                    float a0 = i * MathHelper.TAU / seg, a1 = (i + 1) * MathHelper.TAU / seg;
                    float w0 = MathHelper.sin(a0 * 6f + phase), w1 = MathHelper.sin(a1 * 6f + phase);
                    float h0 = MathHelper.cos(a0 * 6f + phase), h1 = MathHelper.cos(a1 * 6f + phase);
                    float r0 = r + w0 * t, r1 = r + w1 * t;
                    int c = FxColor.multDark(col(i * 360 / seg, alpha), 0.55f + 0.2f * vine);
                    m.beam(MathHelper.cos(a0) * r0, h0 * t, MathHelper.sin(a0) * r0,
                            MathHelper.cos(a1) * r1, h1 * t, MathHelper.sin(a1) * r1, t * 0.7f, c, c);
                }
            }
            int count = 18;
            for (int i = 0; i < count; i++) {
                float a = i * MathHelper.TAU / count + hash(i) * 0.25f;
                float len = 0.05f + hash(i + 31) * 0.06f;
                float up = (hash(i + 77) - 0.35f) * 0.9f;
                float cx = MathHelper.cos(a), cz = MathHelper.sin(a);
                float bx = cx * r, bz = cz * r;
                float tx = cx * (r + len), ty = up * len, tz = cz * (r + len);
                float side = t * 0.6f;
                int base = FxColor.multDark(col(i * 20, alpha), 0.45f);
                int tip = col(i * 20 + 90, alpha);
                m.tri(bx - cz * side, 0f, bz + cx * side, base, bx + cz * side, 0f, bz - cx * side, base, tx, ty, tz, tip);
                m.tri(bx, -side, bz, base, bx, side, bz, base, tx, ty, tz, tip);
            }
        });
        if (halo.glow.isValue()) {
            float g = halo.glowSize.getValue();
            float flicker = 0.75f + 0.25f * MathHelper.sin(time * 9f);
            queue.submitCustom(matrices, CosmeticLayers.GLOW, (entry, vc) -> {
                Mesh m = new Mesh(vc, entry);
                m.ring(0f, r, r + t + g, seg, 0f, i -> col(i * 360 / seg, 0.35f * glowAlpha * flicker), i -> col(i * 360 / seg, 0f));
            });
        }
    }

    private void starCrown(MatrixStack matrices, OrderedRenderCommandQueue queue, float alpha, float glowAlpha, float time) {
        int seg = halo.segments();
        int points = Math.max(3, halo.points.getInt());
        float r = halo.size.getValue();
        float t = halo.thickness.getValue();
        float band = t * 2.2f;
        float spike = r * 0.7f;
        queue.submitCustom(matrices, CosmeticLayers.SOFT, (entry, vc) -> {
            Mesh m = new Mesh(vc, entry);
            wall(m, r, 0f, band, seg, alpha);
            m.ring(0f, r - t * 0.5f, r + t * 0.5f, seg, 0f, i -> col(i * 360 / seg, alpha), i -> col(i * 360 / seg, alpha));
            for (int i = 0; i < points; i++) {
                float a = i * MathHelper.TAU / points;
                float half = MathHelper.PI / points * 0.55f;
                float al = a - half, ar = a + half;
                int base = col(i * 360 / points, alpha);
                int tip = col(i * 360 / points + 120, alpha);
                float tx = MathHelper.cos(a) * r, tz = MathHelper.sin(a) * r;
                m.tri(MathHelper.cos(al) * r, band, MathHelper.sin(al) * r, base,
                        MathHelper.cos(ar) * r, band, MathHelper.sin(ar) * r, base,
                        tx * 1.05f, band + spike, tz * 1.05f, tip);
                m.tri(tx * 0.9f, band, tz * 0.9f, base, tx * 1.1f, band, tz * 1.1f, base, tx * 1.05f, band + spike, tz * 1.05f, tip);
            }
        });
        queue.submitCustom(matrices, CosmeticLayers.GLOW, (entry, vc) -> {
            Mesh m = new Mesh(vc, entry);
            for (int i = 0; i < points; i++) {
                float a = i * MathHelper.TAU / points;
                float twinkle = 0.5f + 0.5f * MathHelper.sin(time * 3.5f + i * 1.7f);
                m.sparkle(MathHelper.cos(a) * r * 1.05f, band + spike, MathHelper.sin(a) * r * 1.05f,
                        0.03f + 0.04f * twinkle, col(i * 360 / points + 120, glowAlpha * (0.4f + 0.6f * twinkle)));
            }
            if (halo.glow.isValue()) {
                float g = halo.glowSize.getValue();
                m.ring(band * 0.5f, r, r + g, seg, 0f, i -> col(i * 360 / seg, 0.4f * glowAlpha), i -> col(i * 360 / seg, 0f));
            }
        });
    }

    private void horns(MatrixStack matrices, OrderedRenderCommandQueue queue, float alpha, float glowAlpha, float time) {
        float len = halo.hornLength.getValue();
        int steps = Math.max(8, halo.segments() / 4);
        int sides = 7;
        queue.submitCustom(matrices, CosmeticLayers.SOFT, (entry, vc) -> {
            Mesh m = new Mesh(vc, entry);
            for (int side = -1; side <= 1; side += 2) {
                float[][] ring0 = null;
                for (int k = 0; k <= steps; k++) {
                    float u = k / (float) steps;
                    float[] p = hornPoint(u, side, len);
                    float[] q = hornPoint(Math.min(1f, u + 0.02f), side, len);
                    float[] prev = hornPoint(Math.max(0f, u - 0.02f), side, len);
                    float tx = q[0] - prev[0], ty = q[1] - prev[1], tz = q[2] - prev[2];
                    float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
                    tx /= tl;
                    ty /= tl;
                    tz /= tl;
                    float nx = -tz, ny = 0f, nz = tx;
                    float nl = (float) Math.sqrt(nx * nx + nz * nz);
                    if (nl < 1e-4f) {
                        nx = 1f;
                        nz = 0f;
                        nl = 1f;
                    }
                    nx /= nl;
                    nz /= nl;
                    float bx = ty * nz - tz * ny, by = tz * nx - tx * nz, bz = tx * ny - ty * nx;
                    float radius = 0.055f * (float) Math.pow(1f - u, 0.85f) + 0.003f;
                    float[][] ring = new float[sides + 1][3];
                    for (int s = 0; s <= sides; s++) {
                        float a = s * MathHelper.TAU / sides;
                        float c = MathHelper.cos(a) * radius, sn = MathHelper.sin(a) * radius;
                        ring[s][0] = p[0] + nx * c + bx * sn;
                        ring[s][1] = p[1] + ny * c + by * sn;
                        ring[s][2] = p[2] + nz * c + bz * sn;
                    }
                    if (ring0 != null) {
                        int c0 = FxColor.overCol(FxColor.multDark(col(0, alpha), 0.35f), col(140, alpha), (k - 1) / (float) steps);
                        int c1 = FxColor.overCol(FxColor.multDark(col(0, alpha), 0.35f), col(140, alpha), u);
                        for (int s = 0; s < sides; s++) {
                            m.quad(ring0[s][0], ring0[s][1], ring0[s][2], c0, ring0[s + 1][0], ring0[s + 1][1], ring0[s + 1][2], c0,
                                    ring[s + 1][0], ring[s + 1][1], ring[s + 1][2], c1, ring[s][0], ring[s][1], ring[s][2], c1);
                        }
                    }
                    ring0 = ring;
                }
            }
        });
        if (halo.glow.isValue()) {
            float pulse = 0.6f + 0.4f * MathHelper.sin(time * 2f);
            queue.submitCustom(matrices, CosmeticLayers.GLOW, (entry, vc) -> {
                Mesh m = new Mesh(vc, entry);
                for (int side = -1; side <= 1; side += 2) {
                    float[] tip = hornPoint(1f, side, len);
                    m.sparkle(tip[0], tip[1], tip[2], halo.glowSize.getValue() * 0.6f, col(140, glowAlpha * pulse));
                }
            });
        }
    }

    private static float[] hornPoint(float u, int side, float len) {
        float x = side * (0.2f + u * 0.18f * len + u * u * 0.08f * len);
        float y = -0.08f + u * 0.62f * len - u * u * 0.12f * len;
        float z = 0.02f + u * u * 0.35f * len;
        return new float[]{x, y, z};
    }

    private static float hash(int n) {
        int h = n * 374761393 + 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }
}
