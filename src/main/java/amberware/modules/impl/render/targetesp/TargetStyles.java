package amberware.modules.impl.render.targetesp;

import amberware.modules.impl.render.combatfx.CombatDraw;
import amberware.modules.impl.render.combatfx.CombatLayers;
import amberware.modules.impl.render.combatfx.CombatTextures;
import amberware.util.render.fx.FxColor;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class TargetStyles {
    private TargetStyles() {}

    private static void ghostPos(String style, int i, float t, float radius, float height, float[] out) {
        float a = t + i * (CombatDraw.TAU / 3.0f);
        switch (style) {
            case "Wave" -> {
                out[0] = MathHelper.cos(a) * radius;
                out[1] = height * 0.5f + MathHelper.sin(t * 0.8f) * height * 0.36f + MathHelper.sin(a * 3.0f) * 0.08f;
                out[2] = MathHelper.sin(a) * radius;
            }
            case "Figure 8" -> {
                float s = MathHelper.sin(a), c = MathHelper.cos(a);
                out[0] = s * radius * 1.15f;
                out[1] = height * 0.5f + s * c * height * 0.55f;
                out[2] = c * radius * 0.65f;
            }
            default -> {
                out[0] = MathHelper.cos(a) * radius;
                out[1] = height * 0.5f + MathHelper.sin(t * 1.3f + i * 2.1f) * height * 0.32f;
                out[2] = MathHelper.sin(a) * radius;
            }
        }
    }

    static void ghosts(TargetFrame f, String style, float speed, float glowStrength, float glowSize) {
        if (style.equals("Spiral") || style.equals("Helix")) {
            strands(f, style.equals("Helix"), speed, glowStrength, glowSize);
            return;
        }
        MatrixStack ms = f.matrices;
        VertexConsumer core = f.buffers.getBuffer(CombatLayers.sprite(CombatTextures.GLOW_DOT, f.walls));
        VertexConsumer glow = f.buffers.getBuffer(CombatLayers.sprite(CombatTextures.GLOW_SOFT, f.walls));
        float radius = f.width * 0.7f + 0.35f + 0.25f * (1.0f - f.alpha) + f.lock * 0.4f;
        float t = f.time * 1.6f * speed;
        int tail = f.count(12);
        float lag = 0.045f;
        float[] p = new float[3];
        for (int i = 0; i < 3; i++) {
            for (int s = tail - 1; s >= 0; s--) {
                ghostPos(style, i, t - s * lag * 1.6f * speed, radius, f.height, p);
                float k = 1.0f - (float) s / tail;
                float size = (0.07f + 0.17f * k) * (0.7f + 0.3f * f.alpha);
                int c = f.colour(i * 120 + s * 6, k);
                CombatDraw.sprite(core, ms, f.x + p[0], f.y + p[1], f.z + p[2], size, 0.0f, c);
                if (s % 2 == 0) {
                    int g = f.colour(i * 120 + s * 6, k * glowStrength);
                    CombatDraw.sprite(glow, ms, f.x + p[0], f.y + p[1], f.z + p[2], size * 4.5f * glowSize, 0.0f, g);
                }
            }
        }
    }

    private static void strands(TargetFrame f, boolean helix, float speed, float glowStrength, float glowSize) {
        MatrixStack ms = f.matrices;
        VertexConsumer core = f.buffers.getBuffer(CombatLayers.sprite(CombatTextures.GLOW_DOT, f.walls));
        VertexConsumer glow = f.buffers.getBuffer(CombatLayers.sprite(CombatTextures.GLOW_SOFT, f.walls));
        int strands = helix ? 2 : 3;
        int per = f.count(helix ? 26 : 16);
        float radius = helix ? f.width * 0.75f + 0.15f : f.width * 0.6f + 0.25f;
        float t = f.time * 2.2f * speed;
        for (int strand = 0; strand < strands; strand++) {
            float offset = strand * CombatDraw.TAU / strands;
            for (int j = 0; j < per; j++) {
                float k = (float) j / per;
                float y = helix ? k * f.height : (0.35f + 0.3f * MathHelper.sin(t * 0.5f + j * 0.2f) + strand * 0.25f) * f.height;
                float a = t + offset + (helix ? k * CombatDraw.TAU * 1.5f : j * 0.12f);
                double px = f.x + MathHelper.cos(a) * radius, py = f.y + y, pz = f.z + MathHelper.sin(a) * radius;
                float fade = helix ? 0.35f + 0.65f * (0.5f + 0.5f * MathHelper.sin(a - t)) : 1.0f - k * 0.6f;
                float size = (helix ? 0.11f : 0.09f) * (0.6f + 0.4f * f.alpha);
                CombatDraw.sprite(core, ms, px, py, pz, size, 0.0f, f.colour(strand * 140 + j * 8, fade));
                if (j % 3 == 0) {
                    CombatDraw.sprite(glow, ms, px, py, pz, size * 5.0f * glowSize, 0.0f, f.colour(strand * 140 + j * 8, fade * glowStrength));
                }
            }
        }
    }

    static void image(TargetFrame f, String kind, float speed, float size) {
        Identifier texture = switch (kind) {
            case "Halo" -> CombatTextures.HALO;
            case "Arrow" -> CombatTextures.ARROW;
            default -> CombatTextures.MARKER;
        };
        VertexConsumer buf = f.buffers.getBuffer(CombatLayers.sprite(texture, f.walls));
        MatrixStack ms = f.matrices;
        int c1 = f.colour(0, 1.0f), c2 = f.colour(90, 1.0f), c3 = f.colour(180, 1.0f), c4 = f.colour(270, 1.0f);
        float squash = 1.0f - 0.3f * f.hurt;
        if (kind.equals("Arrow")) {
            float bob = MathHelper.sin(f.time * 3.3f * speed) * 0.12f;
            CombatDraw.billboard(ms, f.x, f.y + f.height + 0.5f + bob + f.lock * 0.6f, f.z);
            float s = size * 0.45f * squash * (0.6f + 0.4f * f.alpha);
            CombatDraw.sprite(buf, ms.peek().getPositionMatrix(), s, c1, c2, c3, c4);
            ms.pop();
            return;
        }
        CombatDraw.billboard(ms, f.x, f.y + f.height * 0.55f, f.z);
        float swing = (MathHelper.sin(f.time * speed) + 1.0f) * 0.5f * 720.0f + f.lock * 180.0f;
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(swing));
        float s = (size + 0.8f * (1.0f - f.alpha) + f.lock * 0.7f) * squash * Math.max(0.8f, f.height / 1.8f);
        CombatDraw.sprite(buf, ms.peek().getPositionMatrix(), s, c1, c2, c3, c4);
        ms.pop();
    }

    static void ring(TargetFrame f, float speed) {
        float period = 1.8f / speed;
        float phase = (f.time % period) / period;
        boolean up = phase < 0.5f;
        float raw = up ? phase * 2.0f : 2.0f - phase * 2.0f;
        float eased = raw < 0.5f ? 2.0f * raw * raw : 1.0f - (float) Math.pow(-2.0f * raw + 2.0f, 2.0f) / 2.0f;
        float y = (float) f.y + f.height * eased;
        float velocity = raw < 0.5f ? 4.0f * raw : 4.0f * (1.0f - raw);
        float trail = (up ? -1.0f : 1.0f) * f.height * (0.1f + 0.14f * velocity);
        float radius = f.width * 0.75f + 0.25f + 0.35f * (1.0f - f.alpha) + f.lock * 0.5f;
        int segs = f.count(72);
        Matrix4f m = f.matrices.peek().getPositionMatrix();
        VertexConsumer fill = f.buffers.getBuffer(CombatLayers.glow(f.walls));
        for (int i = 0; i < segs; i++) {
            float a0 = (float) i / segs * CombatDraw.TAU, a1 = (float) (i + 1) / segs * CombatDraw.TAU;
            int c = f.colour(i * 360 / segs, 0.55f);
            int clear = FxColor.replAlpha(c, 0);
            float x0 = (float) f.x + MathHelper.cos(a0) * radius, z0 = (float) f.z + MathHelper.sin(a0) * radius;
            float x1 = (float) f.x + MathHelper.cos(a1) * radius, z1 = (float) f.z + MathHelper.sin(a1) * radius;
            fill.vertex(m, x0, y, z0).color(c);
            fill.vertex(m, x1, y, z1).color(c);
            fill.vertex(m, x1, y + trail, z1).color(clear);
            fill.vertex(m, x0, y + trail, z0).color(clear);
        }
        CombatDraw.ring(fill, m, (float) f.x, y, (float) f.z, radius + 0.03f, 0.06f, f.colour(0, 0.9f), segs);
    }

    static void donut(TargetFrame f, float speed, float dotSize) {
        VertexConsumer buf = f.buffers.getBuffer(CombatLayers.sprite(CombatTextures.GLOW_DOT, f.walls));
        MatrixStack ms = f.matrices;
        float period = 1.4f / speed;
        float phase = (f.time % period) / period;
        boolean down = phase >= 0.5f;
        float raw = down ? phase * 2.0f - 1.0f : 1.0f - phase * 2.0f;
        float eased = raw < 0.5f ? 2.0f * raw * raw : 1.0f - (float) Math.pow(-2.0f * raw + 2.0f, 2.0f) / 2.0f;
        float yBase = 0.12f + eased * Math.max(0.2f, f.height - 0.24f);
        float dir = down ? -1.0f : 1.0f;
        float spin = f.time * speed * 2.2f;
        float radius = f.width * 0.7f + 0.15f + f.lock * 0.45f;
        int count = f.count(56);
        for (int layer = 2; layer >= 0; layer--) {
            float layerAlpha = layer == 0 ? 1.0f : 0.42f - layer * 0.1f;
            float yLayer = yBase + dir * layer * 0.075f;
            float r = radius + layer * 0.03f;
            for (int i = 0; i < count; i++) {
                float a = (float) i / count * CombatDraw.TAU + spin + layer * 0.2f;
                float size = (0.2f + layer * 0.02f) * dotSize * (0.7f + 0.3f * f.alpha);
                CombatDraw.sprite(buf, ms, f.x + MathHelper.cos(a) * r, f.y + yLayer, f.z + MathHelper.sin(a) * r, size,
                        (float) Math.toDegrees(-a) + spin * 80.0f, f.colour(i * 360 / count, layerAlpha));
            }
        }
    }

    static void cubes(TargetFrame f, float speed) {
        MatrixStack ms = f.matrices;
        VertexConsumer glow = f.buffers.getBuffer(CombatLayers.sprite(CombatTextures.GLOW_SOFT, f.walls));
        VertexConsumer fill = f.buffers.getBuffer(CombatLayers.glow(f.walls));
        VertexConsumer line = f.buffers.getBuffer(CombatLayers.lines(f.walls));
        float turn = MathHelper.cos(f.time * 0.5f * speed) * 360.0f + f.hurt * 20.0f;
        float width = f.width * 1.05f + f.lock * 0.6f;
        float sizeFactor = (1.0f - 0.3f * f.hurt) * f.alpha;
        int step = Math.max(6, Math.round(12 / f.quality));
        for (int i = 0; i < 360; i += step) {
            float ox = MathHelper.sin((float) Math.toRadians(i + turn)) * width;
            float oz = MathHelper.cos((float) Math.toRadians(i + turn)) * width;
            float oy = f.height * Math.abs(MathHelper.sin(i));
            double cx = f.x + ox, cy = f.y + oy, cz = f.z + oz;
            int c = f.colour(i, 1.0f);

            CombatDraw.sprite(glow, ms, cx, cy, cz, 0.6f * sizeFactor, 0.0f, FxColor.multAlpha(c, 0.35f));

            Vector3f toTarget = new Vector3f(-ox, -oy, -oz).normalize();
            ms.push();
            ms.translate(cx, cy, cz);
            ms.multiply(new Quaternionf().rotationTo(new Vector3f(0.0f, 1.0f, 0.0f), toTarget));
            Matrix4f m = ms.peek().getPositionMatrix();
            float s = 0.06f * sizeFactor;
            CombatDraw.cube(fill, m, s, FxColor.multAlpha(c, 0.25f));
            CombatDraw.cubeEdges(line, m, s, c);
            ms.pop();
        }
    }
}
