package amberware.modules.impl.render.deathmarker;

import amberware.modules.impl.render.combatfx.CombatDraw;
import amberware.modules.impl.render.combatfx.CombatLayers;
import amberware.modules.impl.render.combatfx.CombatTextures;
import amberware.util.render.fx.FxColor;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

public final class DeathRenderer {
    private DeathRenderer() {}

    public static void render(VertexConsumerProvider.Immediate buffers, MatrixStack ms, String style, DeathRecord r,
                              double camX, double camY, double camZ, int colour, float height, boolean walls, float time) {
        float a = r.alpha;
        if (a <= 0.005f) return;
        double x = r.pos.x - camX, y = r.pos.y - camY, z = r.pos.z - camZ;
        Matrix4f m = ms.peek().getPositionMatrix();
        VertexConsumer glow = buffers.getBuffer(CombatLayers.glow(walls));
        float breathe = 0.5f + 0.5f * MathHelper.sin(time * 2.0f + r.colourIndex);
        CombatDraw.disc(glow, m, (float) x, (float) y + 0.02f, (float) z, 0.9f, FxColor.multAlpha(colour, 0.22f * a), 32);
        CombatDraw.ring(glow, m, (float) x, (float) y + 0.03f, (float) z, 0.8f + breathe * 0.25f, 0.06f, FxColor.multAlpha(colour, 0.5f * a), 40);

        switch (style) {
            case "Pillar" -> {
                CombatDraw.column(glow, m, (float) x, (float) y, (float) z, 0.22f, height, FxColor.multAlpha(colour, 0.5f * a),
                        FxColor.replAlpha(colour, 0), 24);
                CombatDraw.column(glow, m, (float) x, (float) y, (float) z, 0.42f, height * 0.6f, FxColor.multAlpha(colour, 0.16f * a),
                        FxColor.replAlpha(colour, 0), 24);
                VertexConsumer dots = buffers.getBuffer(CombatLayers.sprite(CombatTextures.GLOW_DOT, walls));
                for (int i = 0; i < 6; i++) {
                    float k = (time * 0.25f + i / 6.0f) % 1.0f;
                    float ang = i * 1.7f + time;
                    CombatDraw.sprite(dots, ms, x + MathHelper.cos(ang) * 0.2f, y + k * height, z + MathHelper.sin(ang) * 0.2f,
                            0.16f, 0.0f, FxColor.multAlpha(colour, a * MathHelper.sin(k * (float) Math.PI)));
                }
            }
            case "Tombstone" -> {
                VertexConsumer solid = buffers.getBuffer(CombatLayers.solid(walls));
                VertexConsumer lines = buffers.getBuffer(CombatLayers.lines(walls));
                ms.push();
                ms.translate(x, y, z);
                ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(r.colourIndex));
                Matrix4f t = ms.peek().getPositionMatrix();
                int stone = FxColor.getColor(58, 60, 72, (int) (235 * a));
                int base = FxColor.getColor(42, 44, 54, (int) (235 * a));
                CombatDraw.box(solid, t, -0.32f, 0.0f, -0.16f, 0.32f, 0.12f, 0.16f, base);
                CombatDraw.box(solid, t, -0.22f, 0.12f, -0.08f, 0.22f, 0.8f, 0.08f, stone);
                CombatDraw.box(solid, t, -0.15f, 0.8f, -0.08f, 0.15f, 0.9f, 0.08f, stone);
                int edge = FxColor.multAlpha(colour, a);
                CombatDraw.boxEdges(lines, t, -0.22f, 0.12f, -0.08f, 0.22f, 0.8f, 0.08f, edge);
                VertexConsumer g2 = buffers.getBuffer(CombatLayers.glow(walls));
                int cross = FxColor.multAlpha(colour, (0.6f + 0.4f * breathe) * a);
                for (float face : new float[]{-0.082f, 0.082f}) {
                    CombatDraw.quad(g2, t, -0.025f, 0.32f, face, 0.025f, 0.32f, face, 0.025f, 0.7f, face, -0.025f, 0.7f, face, cross);
                    CombatDraw.quad(g2, t, -0.12f, 0.56f, face, 0.12f, 0.56f, face, 0.12f, 0.61f, face, -0.12f, 0.61f, face, cross);
                }
                ms.pop();
            }
            default -> {
                float bob = MathHelper.sin(time * 1.8f + r.colourIndex) * 0.12f;
                double sy = y + 1.25 + bob;
                VertexConsumer back = buffers.getBuffer(CombatLayers.sprite(CombatTextures.GLOW_SOFT, walls));
                CombatDraw.sprite(back, ms, x, sy, z, 1.6f, 0.0f, FxColor.multAlpha(colour, 0.35f * a));
                VertexConsumer skull = buffers.getBuffer(CombatLayers.spriteSolid(CombatTextures.SKULL, walls));
                CombatDraw.sprite(skull, ms, x, sy, z, 0.6f, MathHelper.sin(time * 1.1f + r.colourIndex) * 6.0f,
                        FxColor.multAlpha(FxColor.overCol(colour, 0xFFFFFFFF, 0.55f), a));
                VertexConsumer lines = buffers.getBuffer(CombatLayers.lines(walls));
                CombatDraw.line(lines, m, (float) x, (float) y + 0.05f, (float) z, (float) x, (float) sy - 0.35f, (float) z,
                        FxColor.multAlpha(colour, 0.5f * a), FxColor.replAlpha(colour, 0));
            }
        }
    }
}
