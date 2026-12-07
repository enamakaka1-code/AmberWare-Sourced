package amberware.modules.impl.render.targetesp;

import amberware.modules.impl.render.combatfx.CombatDraw;
import amberware.modules.impl.render.combatfx.CombatLayers;
import amberware.modules.impl.render.combatfx.CombatTextures;
import amberware.util.render.fx.FxColor;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

final class TargetReticle {
    private TargetReticle() {}

    static void render(TargetFrame f, float speed, boolean healthArc, boolean scanRing) {
        MatrixStack ms = f.matrices;
        VertexConsumer buf = f.buffers.getBuffer(CombatLayers.glow(f.walls));
        float size = Math.max(f.width, f.height * 0.55f) * 0.95f;
        float spread = size * (1.0f + f.lock * 0.9f) * (1.0f - 0.12f * f.hurt);
        float thick = Math.max(0.025f, size * 0.045f);
        float arm = size * 0.42f;

        CombatDraw.billboard(ms, f.x, f.y + f.height * 0.5f, f.z);
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(f.time * 25.0f * speed + f.lock * 90.0f));
        Matrix4f m = ms.peek().getPositionMatrix();
        for (int corner = 0; corner < 4; corner++) {
            float sx = corner == 0 || corner == 3 ? -1.0f : 1.0f;
            float sy = corner < 2 ? 1.0f : -1.0f;
            int c = f.colour(corner * 90, 0.95f);
            float cx = sx * spread, cy = sy * spread;
            rect(buf, m, cx, cy, cx - sx * arm, cy - sy * thick, c);
            rect(buf, m, cx, cy, cx - sx * thick, cy - sy * arm, c);
        }
        ms.pop();

        CombatDraw.billboard(ms, f.x, f.y + f.height * 0.5f, f.z);
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-f.time * 60.0f * speed));
        m = ms.peek().getPositionMatrix();
        int dashes = f.count(16);
        float inner = size * 0.62f;
        for (int i = 0; i < dashes; i++) {
            float a0 = (float) i / dashes * CombatDraw.TAU;
            float a1 = a0 + CombatDraw.TAU / dashes * 0.55f;
            arc(buf, m, inner, thick * 0.8f, a0, a1, 4, f.colour(i * 360 / dashes, 0.6f));
        }
        ms.pop();

        if (healthArc) {
            CombatDraw.billboard(ms, f.x, f.y + f.height * 0.5f, f.z);
            m = ms.peek().getPositionMatrix();
            float r = size * 0.8f;
            float start = (float) Math.PI * 0.5f;
            int back = FxColor.getColor(0, 0.25f * f.alpha);
            arc(buf, m, r, thick * 1.4f, start - CombatDraw.TAU, start, f.count(48), back);
            int health = FxColor.multAlpha(FxColor.overCol(0xFF4ADE80, 0xFFFF4545, 1.0f - f.health), f.alpha);
            arc(buf, m, r, thick * 1.4f, start - CombatDraw.TAU * f.health, start, f.count(48), health);
            ms.pop();
        }

        VertexConsumer dot = f.buffers.getBuffer(CombatLayers.sprite(CombatTextures.GLOW_DOT, f.walls));
        CombatDraw.sprite(dot, ms, f.x, f.y + f.height * 0.5f, f.z, size * 0.22f * (1.0f + f.hurt), 0.0f, f.colour(0, 0.9f));

        if (scanRing) {
            float sweep = 0.5f + 0.5f * MathHelper.sin(f.time * 2.4f * speed);
            float y = (float) f.y + f.height * sweep;
            Matrix4f world = ms.peek().getPositionMatrix();
            float radius = f.width * 0.75f + 0.12f;
            CombatDraw.ring(buf, world, (float) f.x, y, (float) f.z, radius, 0.05f, f.colour(200, 0.7f), f.count(48));
            CombatDraw.ring(buf, world, (float) f.x, y, (float) f.z, radius + 0.05f, 0.05f, f.colour(200, 0.25f), f.count(48));
        }
    }

    private static void rect(VertexConsumer buf, Matrix4f m, float x0, float y0, float x1, float y1, int c) {
        buf.vertex(m, x0, y0, 0.0f).color(c);
        buf.vertex(m, x1, y0, 0.0f).color(c);
        buf.vertex(m, x1, y1, 0.0f).color(c);
        buf.vertex(m, x0, y1, 0.0f).color(c);
    }

    private static void arc(VertexConsumer buf, Matrix4f m, float radius, float width, float a0, float a1, int segments, int c) {
        float inner = radius - width * 0.5f, outer = radius + width * 0.5f;
        for (int i = 0; i < segments; i++) {
            float b0 = MathHelper.lerp((float) i / segments, a0, a1);
            float b1 = MathHelper.lerp((float) (i + 1) / segments, a0, a1);
            float c0 = MathHelper.cos(b0), s0 = MathHelper.sin(b0), c1 = MathHelper.cos(b1), s1 = MathHelper.sin(b1);
            buf.vertex(m, c0 * inner, s0 * inner, 0.0f).color(c);
            buf.vertex(m, c0 * outer, s0 * outer, 0.0f).color(c);
            buf.vertex(m, c1 * outer, s1 * outer, 0.0f).color(c);
            buf.vertex(m, c1 * inner, s1 * inner, 0.0f).color(c);
        }
    }
}
