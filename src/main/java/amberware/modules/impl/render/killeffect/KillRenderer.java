package amberware.modules.impl.render.killeffect;

import amberware.modules.impl.render.combatfx.CombatDraw;
import amberware.modules.impl.render.combatfx.CombatLayers;
import amberware.modules.impl.render.combatfx.CombatTextures;
import amberware.util.render.fx.FxColor;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

import java.util.Random;
import java.util.function.IntUnaryOperator;

public final class KillRenderer {
    private KillRenderer() {}

    public record Frame(VertexConsumerProvider.Immediate buffers, MatrixStack matrices, double camX, double camY, double camZ,
                        float beamHeight, float beamWidth, float quality, IntUnaryOperator palette) {
        int colour(KillMoment k, int offset, float a) {
            return FxColor.multAlpha(palette.applyAsInt(k.colourIndex + offset), MathHelper.clamp(a, 0.0f, 1.0f));
        }
    }

    public static void render(Frame f, KillMoment k) {
        if (k.alpha <= 0.005f) return;
        switch (k.style) {
            case "Soul" -> soul(f, k);
            case "Lightning" -> lightning(f, k);
            case "Shatter" -> shatter(f, k);
            default -> beam(f, k);
        }
    }

    private static void beam(Frame f, KillMoment k) {
        VertexConsumer buf = f.buffers().getBuffer(CombatLayers.glow(false));
        Matrix4f m = f.matrices().peek().getPositionMatrix();
        float x = (float) (k.x - f.camX()), y = (float) (k.y - f.camY()) + 0.035f, z = (float) (k.z - f.camZ());
        float grow = CombatDraw.smooth(Math.min(k.progress * 3.5f, 1.0f));
        float h = f.beamHeight() * grow;
        float base = f.beamWidth() * k.radius;
        float spin = k.seconds * 0.85f;
        float pulse = 0.9f + 0.1f * MathHelper.sin(k.seconds * 4.0f);
        boolean shockwave = k.style.equals("Shockwave");

        if (!shockwave) {
            boolean pillar = k.style.equals("Pillar");
            petals(buf, m, x, y, z, h, base * (pillar ? 0.38f : 0.72f), spin, f.colour(k, 0, (pillar ? 0.75f : 0.6f) * k.alpha * pulse),
                    pillar ? 10 : 6);
            if (!pillar) petals(buf, m, x, y, z, h * 0.82f, base * 1.28f, -spin * 0.55f, f.colour(k, 60, 0.22f * k.alpha), 8);
            CombatDraw.disc(buf, m, x, y + 0.01f, z, base * 2.25f * (0.55f + 0.45f * grow), f.colour(k, 0, 0.17f * k.alpha), 56);
            CombatDraw.disc(buf, m, x, y + h * 0.98f, z, base * 0.92f * k.alpha, f.colour(k, 120, 0.12f * k.alpha), 40);
        }
        int rings = shockwave ? 5 : 3;
        float spread = shockwave ? 4.0f : 2.25f;
        for (int i = 0; i < rings; i++) {
            float wave = (k.progress + i * (0.66f / rings)) % 1.0f;
            float radius = base * (1.05f + wave * spread);
            float a = (shockwave ? 0.36f : 0.2f) * k.alpha * (1.0f - wave);
            CombatDraw.ring(buf, m, x, y + i * 0.025f, z, radius, 0.035f + wave * 0.05f, f.colour(k, i * 40, a), 64);
        }
    }

    private static void petals(VertexConsumer buf, Matrix4f m, float x, float y, float z, float h, float halfWidth, float spin, int c, int count) {
        if (FxColor.alpha(c) == 0 || h <= 0.01f) return;
        int edge = FxColor.multAlpha(c, 0.33f), clear = FxColor.replAlpha(c, 0);
        for (int i = 0; i < count; i++) {
            float a = spin + (float) i / count * CombatDraw.TAU;
            float dx = MathHelper.cos(a) * halfWidth, dz = MathHelper.sin(a) * halfWidth;
            buf.vertex(m, x - dx, y, z - dz).color(edge);
            buf.vertex(m, x, y + h * 0.08f, z).color(c);
            buf.vertex(m, x, y + h, z).color(clear);
            buf.vertex(m, x + dx, y, z + dz).color(edge);
        }
    }

    private static float[] soulPos(Frame f, KillMoment k, float t, float duration) {
        float p = MathHelper.clamp(t / duration, 0.0f, 1.0f);
        float rise = 1.0f - (1.0f - p) * (1.0f - p);
        float sway = k.radius * 0.35f * (0.3f + 0.7f * p);
        return new float[]{
                (float) (k.x - f.camX()) + MathHelper.sin(t * 3.1f + k.colourIndex) * sway,
                (float) (k.y - f.camY()) + k.height * 0.55f + rise * f.beamHeight() * 0.6f,
                (float) (k.z - f.camZ()) + MathHelper.cos(t * 2.3f + k.colourIndex) * sway
        };
    }

    private static void soul(Frame f, KillMoment k) {
        float duration = k.duration;
        MatrixStack ms = f.matrices();
        VertexConsumer core = f.buffers().getBuffer(CombatLayers.sprite(CombatTextures.GLOW_DOT, false));
        VertexConsumer glow = f.buffers().getBuffer(CombatLayers.sprite(CombatTextures.GLOW_SOFT, false));
        int tail = Math.max(6, Math.round(16 * f.quality()));
        for (int s = tail - 1; s >= 0; s--) {
            float t = k.seconds - s * 0.035f;
            if (t < 0.0f) continue;
            float[] p = soulPos(f, k, t, duration);
            float w = 1.0f - (float) s / tail;
            float size = (0.1f + 0.3f * w) * (1.0f - k.progress * 0.4f);
            CombatDraw.sprite(core, ms, p[0], p[1], p[2], size, 0.0f, f.colour(k, s * 8, w * k.alpha));
        }
        float[] head = soulPos(f, k, k.seconds, duration);
        CombatDraw.sprite(glow, ms, head[0], head[1], head[2], 1.6f, 0.0f, f.colour(k, 0, 0.45f * k.alpha));
        for (int i = 0; i < 2; i++) {
            float a = k.seconds * 6.0f + i * (float) Math.PI;
            CombatDraw.sprite(core, ms, head[0] + MathHelper.cos(a) * 0.38f, head[1] + MathHelper.sin(a * 0.7f) * 0.2f,
                    head[2] + MathHelper.sin(a) * 0.38f, 0.12f, 0.0f, f.colour(k, 180, k.alpha));
        }
        VertexConsumer buf = f.buffers().getBuffer(CombatLayers.glow(false));
        Matrix4f m = ms.peek().getPositionMatrix();
        float x = (float) (k.x - f.camX()), y = (float) (k.y - f.camY()) + 0.03f, z = (float) (k.z - f.camZ());
        CombatDraw.disc(buf, m, x, y, z, k.radius * 1.6f, f.colour(k, 0, 0.2f * k.alpha), 40);
        CombatDraw.ring(buf, m, x, y, z, k.radius * (1.0f + k.progress * 2.5f), 0.06f, f.colour(k, 90, 0.35f * k.alpha * (1.0f - k.progress)), 56);
    }

    private static final float[] STRIKES = {0.0f, 0.14f, 0.32f};

    private static void lightning(Frame f, KillMoment k) {
        VertexConsumer buf = f.buffers().getBuffer(CombatLayers.glow(false));
        Matrix4f m = f.matrices().peek().getPositionMatrix();
        float x = (float) (k.x - f.camX()), y = (float) (k.y - f.camY()), z = (float) (k.z - f.camZ());
        float top = y + f.beamHeight() * 1.5f + 3.0f;
        for (int s = 0; s < STRIKES.length; s++) {
            float since = k.seconds - STRIKES[s];
            if (since < 0.0f) continue;
            float flash = since < 0.09f ? 1.0f : Math.max(0.0f, 0.35f - (since - 0.09f) * 1.2f);
            if (flash <= 0.0f) continue;
            Random r = new Random(k.seed + s * 7919L);
            int c = f.colour(k, s * 50, flash * k.alpha);
            int white = FxColor.multAlpha(FxColor.overCol(c, 0xFFFFFFFF, 0.65f), flash * k.alpha);
            bolt(buf, m, r, x, top, z, x, y + 0.05f, z, 12, 0.55f, c, white, true);
        }
        float scorch = Math.min(1.0f, k.seconds * 6.0f);
        CombatDraw.disc(buf, m, x, y + 0.02f, z, k.radius * 2.2f * scorch, f.colour(k, 0, 0.3f * k.alpha), 48);
        CombatDraw.ring(buf, m, x, y + 0.03f, z, k.radius * (1.2f + k.progress * 4.0f), 0.08f, f.colour(k, 30, 0.45f * k.alpha * (1.0f - k.progress)), 64);
    }

    private static void bolt(VertexConsumer buf, Matrix4f m, Random r, float x0, float y0, float z0, float x1, float y1, float z1,
                             int steps, float jitter, int glowColour, int coreColour, boolean branches) {
        float px = x0, py = y0, pz = z0;
        for (int i = 1; i <= steps; i++) {
            float t = (float) i / steps;
            float spread = jitter * (1.0f - t * 0.6f);
            float nx = MathHelper.lerp(t, x0, x1) + (i == steps ? 0.0f : (r.nextFloat() - 0.5f) * spread * 2.0f);
            float ny = MathHelper.lerp(t, y0, y1);
            float nz = MathHelper.lerp(t, z0, z1) + (i == steps ? 0.0f : (r.nextFloat() - 0.5f) * spread * 2.0f);
            CombatDraw.ribbon(buf, m, px, py, pz, nx, ny, nz, 0.5f, FxColor.multAlpha(glowColour, 0.35f), FxColor.multAlpha(glowColour, 0.35f));
            CombatDraw.ribbon(buf, m, px, py, pz, nx, ny, nz, 0.08f, coreColour, coreColour);
            if (branches && i > 2 && i < steps - 1 && r.nextFloat() < 0.3f) {
                float bx = nx + (r.nextFloat() - 0.5f) * 3.0f, bz = nz + (r.nextFloat() - 0.5f) * 3.0f;
                bolt(buf, m, r, nx, ny, nz, bx, ny - 1.5f - r.nextFloat() * 1.5f, bz, 4, 0.35f,
                        FxColor.multAlpha(glowColour, 0.7f), FxColor.multAlpha(coreColour, 0.7f), false);
            }
            px = nx;
            py = ny;
            pz = nz;
        }
    }

    private static void initShards(KillMoment k, float quality) {
        Random r = new Random(k.seed);
        int count = Math.max(8, Math.round(20 * quality));
        k.shards = new float[count][];
        for (int i = 0; i < count; i++) {
            float a = r.nextFloat() * CombatDraw.TAU;
            float out = 1.2f + r.nextFloat() * 2.8f;
            k.shards[i] = new float[]{
                    (r.nextFloat() - 0.5f) * k.radius, 0.2f + r.nextFloat() * k.height * 0.9f, (r.nextFloat() - 0.5f) * k.radius,
                    MathHelper.cos(a) * out, 2.5f + r.nextFloat() * 3.5f, MathHelper.sin(a) * out,
                    (r.nextFloat() - 0.5f) * 720.0f, (r.nextFloat() - 0.5f) * 720.0f,
                    (0.05f + r.nextFloat() * 0.09f) * Math.max(0.8f, k.radius)
            };
        }
    }

    private static void shatter(Frame f, KillMoment k) {
        if (k.shards == null) initShards(k, f.quality());
        MatrixStack ms = f.matrices();
        VertexConsumer fill = f.buffers().getBuffer(CombatLayers.glow(false));
        VertexConsumer edges = f.buffers().getBuffer(CombatLayers.lines(false));
        float t = k.seconds;
        float gravity = 9.0f;
        double bx = k.x - f.camX(), by = k.y - f.camY(), bz = k.z - f.camZ();
        for (int i = 0; i < k.shards.length; i++) {
            float[] s = k.shards[i];
            float landT = (s[4] + (float) Math.sqrt(s[4] * s[4] + 2.0f * gravity * s[1])) / gravity;
            float ft = Math.min(t, landT);
            float px = s[0] + s[3] * ft;
            float py = Math.max(0.0f, s[1] + s[4] * ft - 0.5f * gravity * ft * ft);
            float pz = s[2] + s[5] * ft;
            float spin = ft;
            ms.push();
            ms.translate(bx + px, by + py + s[8], bz + pz);
            ms.multiply(new org.joml.Quaternionf().rotationXYZ((float) Math.toRadians(s[6] * spin), (float) Math.toRadians(s[7] * spin), 0.0f));
            Matrix4f m = ms.peek().getPositionMatrix();
            int c = f.colour(k, i * 23, k.alpha);
            CombatDraw.cube(fill, m, s[8], FxColor.multAlpha(c, 0.45f));
            CombatDraw.cubeEdges(edges, m, s[8], c);
            ms.pop();
        }
        float flash = Math.max(0.0f, 1.0f - t * 3.0f);
        if (flash > 0.0f) {
            VertexConsumer glow = f.buffers().getBuffer(CombatLayers.sprite(CombatTextures.GLOW_SOFT, false));
            CombatDraw.sprite(glow, ms, bx, by + k.height * 0.5f, bz, 3.5f * k.radius, 0.0f, f.colour(k, 0, flash * k.alpha));
        }
    }
}
