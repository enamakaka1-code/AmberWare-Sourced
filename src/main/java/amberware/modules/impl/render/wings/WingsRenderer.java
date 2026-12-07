package amberware.modules.impl.render.wings;

import amberware.modules.impl.render.Wings;
import amberware.modules.impl.render.cosmetics.CosmeticLayers;
import amberware.modules.impl.render.cosmetics.Mesh;
import amberware.util.render.fx.FxColor;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

public final class WingsRenderer {
    private final Wings wings;
    private final WingPose pose = new WingPose();
    private TriBatch soft, glow, lines;
    private final float[] tmp = new float[3];

    private float side, cosT, sinT, cosP, sinP, scale;
    private static final float ROOT_X = 0.07f, ROOT_Y = -0.2f, ROOT_Z = 0.14f;

    public WingsRenderer(Wings wings) {
        this.wings = wings;
    }

    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state,
                       PlayerEntityModel model, LivingEntity entity, float fade) {
        String style = wings.style.getSelected();
        float rest = switch (style) {
            case "Butterfly" -> 18f;
            case "Energy" -> 28f;
            default -> 34f;
        };
        float elevationAmount = style.equals("Butterfly") ? 34f : 14f;
        pose.update(state.id, entity, state.isGliding && wings.glide.isValue(),
                wings.flapSpeed.getValue() * (style.equals("Butterfly") ? 1.6f : 1f),
                wings.flapAmount.getValue(), wings.react.isValue(), rest, elevationAmount);

        float alpha = wings.opacity.getValue() * fade;
        float time = (System.nanoTime() % 1_000_000_000_000L) / 1e9f;
        scale = wings.size.getValue();
        TriBatch soft = this.soft = new TriBatch();
        TriBatch glow = this.glow = new TriBatch();
        TriBatch lines = this.lines = new TriBatch();
        for (int s = -1; s <= 1; s += 2) {
            side = s;
            float t = (float) Math.toRadians(pose.sweep), p = (float) Math.toRadians(pose.elevation);
            cosT = MathHelper.cos(t);
            sinT = MathHelper.sin(t);
            cosP = MathHelper.cos(p);
            sinP = MathHelper.sin(p);
            switch (style) {
                case "Demon" -> demon(alpha, fade, time);
                case "Butterfly" -> butterfly(alpha, fade, time);
                case "Energy" -> energy(alpha, fade, time);
                default -> angel(alpha, fade, time);
            }
        }

        matrices.push();
        model.body.applyTransform(matrices);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180f));
        if (!soft.isEmpty()) queue.submitCustom(matrices, CosmeticLayers.SOFT, (entry, vc) -> soft.emit(new Mesh(vc, entry)));
        if (!glow.isEmpty()) queue.submitCustom(matrices, CosmeticLayers.GLOW, (entry, vc) -> glow.emit(new Mesh(vc, entry)));
        if (!lines.isEmpty()) queue.submitCustom(matrices, CosmeticLayers.LINES, (entry, vc) -> lines.emit(new Mesh(vc, entry)));
        matrices.pop();
    }

    private void map(float u, float v, float depth) {
        float uu = u * scale, vv = v * scale;
        tmp[0] = side * (ROOT_X + uu * cosP * cosT);
        tmp[1] = ROOT_Y + vv + uu * sinP;
        tmp[2] = ROOT_Z + uu * cosP * sinT + depth;
    }

    private void tri(TriBatch b, float au, float av, int ca, float bu, float bv, int cb, float cu, float cv, int cc, float depth) {
        map(au, av, depth);
        b.add(tmp[0], tmp[1], tmp[2], ca);
        map(bu, bv, depth);
        b.add(tmp[0], tmp[1], tmp[2], cb);
        map(cu, cv, depth);
        b.add(tmp[0], tmp[1], tmp[2], cc);
    }

    private void line(float au, float av, int ca, float bu, float bv, int cb, float depth) {
        map(au, av, depth);
        lines.add(tmp[0], tmp[1], tmp[2], ca);
        map(bu, bv, depth);
        lines.add(tmp[0], tmp[1], tmp[2], cb);
    }

    private void glowStrip(float au, float av, float bu, float bv, float width, int ca, int cb, float depth) {
        float du = bu - au, dv = bv - av;
        float len = (float) Math.sqrt(du * du + dv * dv);
        if (len < 1e-5f) return;
        float nu = -dv / len * width * 0.5f, nv = du / len * width * 0.5f;
        int ea = FxColor.replAlpha(ca, 0), eb = FxColor.replAlpha(cb, 0);
        tri(glow, au, av, ca, bu, bv, cb, bu + nu, bv + nv, eb, depth);
        tri(glow, au, av, ca, bu + nu, bv + nv, eb, au + nu, av + nv, ea, depth);
        tri(glow, au, av, ca, bu - nu, bv - nv, eb, bu, bv, cb, depth);
        tri(glow, au, av, ca, au - nu, av - nv, ea, bu - nu, bv - nv, eb, depth);
    }

    private int col(int index, float alpha) {
        return FxColor.replAlpha(wings.color.get(index), MathHelper.clamp(alpha, 0f, 1f));
    }

    private float glowStrength() {
        return wings.glowEdges.isValue() ? wings.glowStrength.getValue() : 0f;
    }

    private static float[] armPoint(float t) {
        float u0 = 0f, v0 = 0f, u1 = 0.42f, v1 = 0.34f, u2 = 1.0f, v2 = 0.16f;
        float a = (1 - t) * (1 - t), b = 2 * (1 - t) * t, c = t * t;
        return new float[]{a * u0 + b * u1 + c * u2, a * v0 + b * v1 + c * v2};
    }

    private void feather(TriBatch b, float bu, float bv, float angleDeg, float len, float width, int base, int tip, float depth) {
        float a = (float) Math.toRadians(angleDeg);
        float du = MathHelper.cos(a), dv = MathHelper.sin(a);
        float nu = -dv, nv = du;
        float w = width * 0.5f;
        float mu = bu + du * len * 0.68f, mv = bv + dv * len * 0.68f;
        float tu = bu + du * len, tv = bv + dv * len;
        tri(b, bu - nu * w, bv - nv * w, base, bu + nu * w, bv + nv * w, base, mu + nu * w * 1.15f, mv + nv * w * 1.15f, tip, depth);
        tri(b, bu - nu * w, bv - nv * w, base, mu + nu * w * 1.15f, mv + nv * w * 1.15f, tip, mu - nu * w * 1.15f, mv - nv * w * 1.15f, tip, depth);
        tri(b, mu - nu * w * 1.15f, mv - nv * w * 1.15f, tip, mu + nu * w * 1.15f, mv + nv * w * 1.15f, tip, tu, tv, tip, depth);
    }

    private void angel(float alpha, float fade, float time) {
        float g = glowStrength();
        for (int i = 0; i < 8; i++) {
            float t = 0.42f + i / 7f * 0.58f;
            float[] p = armPoint(t);
            float angle = MathHelper.lerp(i / 7f, -100f, -32f);
            float len = 0.42f + i / 7f * 0.3f;
            int base = col(i * 20, alpha);
            int tip = FxColor.multAlpha(col(i * 20 + 150, alpha), 0.85f);
            feather(soft, p[0], p[1], angle, len, 0.11f, base, tip, 0f);
            if (g > 0) {
                float a = (float) Math.toRadians(angle);
                glowStrip(p[0] + MathHelper.cos(a) * len * 0.6f, p[1] + MathHelper.sin(a) * len * 0.6f,
                        p[0] + MathHelper.cos(a) * len, p[1] + MathHelper.sin(a) * len, 0.05f + 0.06f * g,
                        col(i * 20 + 150, 0.35f * g * fade), col(i * 20 + 150, 0.5f * g * fade), 0.002f);
            }
        }
        for (int i = 0; i < 7; i++) {
            float t = 0.04f + i / 6f * 0.42f;
            float[] p = armPoint(t);
            feather(soft, p[0], p[1], -96f + i * 2f, 0.32f + i * 0.015f, 0.1f,
                    col(i * 15 + 60, alpha), FxColor.multAlpha(col(i * 15 + 200, alpha), 0.85f), 0.004f);
        }
        for (int i = 0; i < 11; i++) {
            float t = i / 10f;
            float[] p = armPoint(t);
            feather(soft, p[0], p[1] + 0.02f, -80f + t * 25f, 0.15f + 0.05f * t, 0.09f,
                    FxColor.overCol(col(i * 12, alpha), FxColor.getColor(255, 255, 255, (int) (alpha * 255)), 0.35f),
                    col(i * 12 + 90, alpha), 0.008f);
        }
        if (g > 0) {
            for (int i = 0; i < 12; i++) {
                float[] a = armPoint(i / 12f), b = armPoint((i + 1) / 12f);
                glowStrip(a[0], a[1], b[0], b[1], 0.04f + 0.05f * g, col(i * 25, 0.5f * g * fade), col(i * 25 + 25, 0.5f * g * fade), 0.01f);
            }
        }
    }

    private void demon(float alpha, float fade, float time) {
        float[][] tips = {{1.05f, 0.24f}, {0.96f, -0.18f}, {0.72f, -0.46f}, {0.38f, -0.56f}};
        float wu = 0.6f, wv = 0.42f, eu = 0.34f, ev = 0.3f;
        float cu = 0.46f, cv = 0.0f;
        int membrane = FxColor.multDark(col(0, alpha * 0.8f), 0.32f);
        int membraneEdge = FxColor.multDark(col(120, alpha * 0.7f), 0.5f);
        float[][] poly = new float[12][];
        int n = 0;
        poly[n++] = new float[]{0f, 0f};
        poly[n++] = new float[]{0.08f, -0.36f};
        for (int i = 3; i >= 0; i--) {
            float[] next = i == 3 ? new float[]{0.08f, -0.36f} : tips[i + 1];
            float su = (tips[i][0] + next[0]) * 0.5f, sv = (tips[i][1] + next[1]) * 0.5f;
            poly[n++] = new float[]{su + (wu - su) * 0.28f, sv + (wv - sv) * 0.28f};
            poly[n++] = tips[i];
        }
        poly[n++] = new float[]{wu, wv};
        poly[n++] = new float[]{eu, ev};
        for (int i = 0; i < n; i++) {
            float[] a = poly[i], b = poly[(i + 1) % n];
            boolean edge = i > 1 && i < 10;
            tri(soft, cu, cv, membrane, a[0], a[1], edge ? membraneEdge : membrane, b[0], b[1], edge ? membraneEdge : membrane, 0f);
        }
        int bone = col(30, Math.min(1f, alpha * 1.1f));
        float g = glowStrength();
        float pulse = 0.75f + 0.25f * MathHelper.sin(time * 3f);
        float[][] bones = {{0f, 0f, eu, ev}, {eu, ev, wu, wv}, {wu, wv, tips[0][0], tips[0][1]}, {wu, wv, tips[1][0], tips[1][1]},
                {wu, wv, tips[2][0], tips[2][1]}, {wu, wv, tips[3][0], tips[3][1]}};
        for (float[] bn : bones) {
            line(bn[0], bn[1], bone, bn[2], bn[3], bone, 0.004f);
            if (g > 0) glowStrip(bn[0], bn[1], bn[2], bn[3], 0.04f + 0.06f * g,
                    col(30, 0.55f * g * fade * pulse), col(150, 0.35f * g * fade * pulse), 0.003f);
        }
        tri(soft, wu, wv, bone, wu + 0.04f, wv + 0.12f, col(150, alpha), wu + 0.07f, wv + 0.02f, bone, 0.005f);
    }

    private void lobe(float fromDeg, float toDeg, float reach, float power, int center, int rim, float depth, boolean outline, float fade) {
        int steps = 22;
        float pu = 0, pv = 0;
        for (int i = 0; i <= steps; i++) {
            float f = i / (float) steps;
            float a = (float) Math.toRadians(MathHelper.lerp(f, fromDeg, toDeg));
            float r = reach * (float) Math.pow(Math.max(0f, MathHelper.sin(f * MathHelper.PI)), power);
            float u = MathHelper.cos(a) * r, v = MathHelper.sin(a) * r;
            if (i > 0) {
                tri(soft, 0f, 0f, center, pu, pv, rim, u, v, rim, depth);
                if (outline) line(pu, pv, FxColor.multDark(rim, 0.4f), u, v, FxColor.multDark(rim, 0.4f), depth + 0.002f);
                float g = glowStrength();
                if (g > 0) glowStrip(pu, pv, u, v, 0.05f * g + 0.02f, FxColor.replAlpha(rim, 0.45f * g * fade),
                        FxColor.replAlpha(rim, 0.45f * g * fade), depth + 0.001f);
            }
            pu = u;
            pv = v;
        }
    }

    private void spot(float u, float v, float r, int color, float depth) {
        int seg = 12;
        int edge = FxColor.replAlpha(color, (int) (FxColor.alpha(color) * 0.6f));
        for (int i = 0; i < seg; i++) {
            float a0 = i * MathHelper.TAU / seg, a1 = (i + 1) * MathHelper.TAU / seg;
            tri(soft, u, v, color, u + MathHelper.cos(a0) * r, v + MathHelper.sin(a0) * r, edge,
                    u + MathHelper.cos(a1) * r, v + MathHelper.sin(a1) * r, edge, depth);
        }
    }

    private void butterfly(float alpha, float fade, float time) {
        int center = FxColor.multDark(col(0, alpha), 0.6f);
        lobe(-12f, 104f, 0.98f, 0.55f, center, col(160, alpha * 0.9f), 0f, true, fade);
        lobe(-118f, -14f, 0.66f, 0.7f, center, col(220, alpha * 0.85f), 0.002f, true, fade);
        int spotColor = FxColor.overCol(col(90, alpha), FxColor.getColor(255, 255, 255, (int) (alpha * 255)), 0.55f);
        spot(0.55f, 0.46f, 0.085f, spotColor, 0.004f);
        spot(0.72f, 0.2f, 0.055f, spotColor, 0.004f);
        spot(0.36f, -0.3f, 0.06f, spotColor, 0.004f);
        spot(0.55f, 0.46f, 0.04f, FxColor.multDark(col(0, alpha), 0.3f), 0.006f);
    }

    private float[] energyEdge(float f) {
        float a = (float) Math.toRadians(MathHelper.lerp(f, 100f, -110f));
        float bulge = MathHelper.sin(f * MathHelper.PI);
        float r = (0.25f + 0.8f * (float) Math.pow(bulge, 0.6)) * (f < 0.55f ? 1f : 0.85f);
        return new float[]{MathHelper.cos(a) * r, MathHelper.sin(a) * r * 0.75f};
    }

    private void energy(float alpha, float fade, float time) {
        float g = Math.max(0.35f, glowStrength());
        int steps = 30;
        float[] prev = energyEdge(0f);
        for (int i = 1; i <= steps; i++) {
            float f = i / (float) steps;
            float[] p = energyEdge(f);
            tri(glow, 0f, 0f, col(0, 0.05f * fade), prev[0], prev[1], col(i * 12, 0.16f * fade), p[0], p[1], col(i * 12 + 12, 0.16f * fade), 0f);
            glowStrip(prev[0], prev[1], p[0], p[1], 0.03f + 0.07f * g, col(i * 12, 0.8f * fade), col(i * 12 + 12, 0.8f * fade), 0.002f);
            prev = p;
        }
        for (int v = 0; v < 6; v++) {
            float f = 0.12f + v * 0.15f;
            float[] end = energyEdge(f);
            float head = (time * 0.8f + v * 0.17f) % 1f;
            int segments = 10;
            for (int k = 0; k < segments; k++) {
                float a = k / (float) segments, b = (k + 1) / (float) segments;
                float bump = Math.max(0f, 1f - Math.abs(a - head) * 6f);
                int c = col(v * 40, (0.12f + 0.75f * bump) * fade * Math.min(1f, alpha + 0.3f));
                glowStrip(end[0] * a, end[1] * a, end[0] * b, end[1] * b, 0.02f + 0.04f * bump, c, c, 0.003f);
            }
        }
    }
}
