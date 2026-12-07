package amberware.modules.impl.render.totemghost;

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

import java.util.function.ToIntFunction;

public final class GhostRenderer {
    private GhostRenderer() {}

    public record Frame(VertexConsumerProvider.Immediate buffers, MatrixStack matrices, double camX, double camY, double camZ,
                        String style, float rise, float spin, boolean halo, boolean rings, ToIntFunction<Ghost> colour) {}

    public static void render(Frame f, Ghost g) {
        if (g.alpha <= 0.005f) return;
        switch (f.style()) {
            case "Echo" -> {
                for (int i = 2; i >= 0; i--) {
                    float p = MathHelper.clamp(g.progress - i * 0.09f, 0.0f, 1.0f);
                    float a = g.alpha * (1.0f - i * 0.3f);
                    body(f, g, ease(p), a, 0.0f, 0.22f, 0.42f);
                }
            }
            case "Shatter" -> {
                float burst = CombatDraw.smooth(MathHelper.clamp((g.progress - 0.12f) * 1.7f, 0.0f, 1.0f));
                body(f, g, ease(g.progress) * 0.4f, g.alpha, burst, 0.3f, 0.55f);
            }
            case "Outline" -> body(f, g, ease(g.progress), g.alpha, 0.0f, 0.0f, 0.8f);
            case "Solid" -> body(f, g, ease(g.progress), g.alpha, 0.0f, 0.45f, 0.0f);
            default -> body(f, g, ease(g.progress), g.alpha, 0.0f, 0.25f, 0.45f);
        }
        float lift = ease(g.progress) * f.rise() * (f.style().equals("Shatter") ? 0.4f : 1.0f);
        double gx = g.x - f.camX(), gy = g.y - f.camY() + lift, gz = g.z - f.camZ();
        int c = f.colour().applyAsInt(g);
        if (f.halo()) {
            VertexConsumer big = f.buffers().getBuffer(CombatLayers.sprite(CombatTextures.GLOW_SOFT, false));
            CombatDraw.sprite(big, f.matrices(), gx, gy + 1.1, gz, 3.0f, 0.0f, FxColor.multAlpha(c, 0.43f * g.alpha));
            VertexConsumer small = f.buffers().getBuffer(CombatLayers.sprite(CombatTextures.GLOW_RING, false));
            CombatDraw.sprite(small, f.matrices(), gx, gy + 1.1, gz, 1.4f, 0.0f, FxColor.multAlpha(c, 0.6f * g.alpha));
        }
        if (f.rings()) {
            VertexConsumer buf = f.buffers().getBuffer(CombatLayers.glow(false));
            for (int i = 0; i < 2; i++) {
                MatrixStack ms = f.matrices();
                ms.push();
                ms.translate(gx, gy + 0.9 + i * 0.35, gz);
                ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(g.progress * 360.0f * (i == 0 ? 1.0f : -1.3f)));
                ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(i == 0 ? 18.0f : -22.0f));
                float r = 0.7f + g.progress * 0.8f + i * 0.15f;
                CombatDraw.ring(buf, ms.peek().getPositionMatrix(), 0.0f, 0.0f, 0.0f, r, 0.07f,
                        FxColor.multAlpha(c, 0.55f * g.alpha), 48);
                ms.pop();
            }
        }
    }

    private static float ease(float t) {
        return 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
    }

    private static void body(Frame f, Ghost g, float ease, float alpha, float burst, float fillAlpha, float lineAlpha) {
        MatrixStack ms = f.matrices();
        GhostPose pose = g.pose;
        double gx = g.x - f.camX(), gy = g.y - f.camY() + ease * f.rise(), gz = g.z - f.camZ();
        Matrix4f[] parts = new Matrix4f[GhostPose.COUNT];
        ms.push();
        ms.translate(gx, gy, gz);
        ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-pose.bodyYaw + ease * f.spin()));
        for (int i = 0; i < GhostPose.COUNT; i++) {
            ms.push();
            if (burst > 0.0f) {
                float[] centre = GhostPose.centre(i);
                float dx = centre[0], dy = centre[1] - 1.1f, dz = centre[2];
                float len = Math.max(0.15f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
                ms.translate(dx / len * burst * 1.4f, dy / len * burst * 1.4f + burst * 0.5f, dz / len * burst * 1.4f);
                ms.translate(centre[0], centre[1], centre[2]);
                ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(burst * (120.0f + i * 47.0f)));
                ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(burst * (i % 2 == 0 ? 90.0f : -110.0f)));
                ms.translate(-centre[0], -centre[1], -centre[2]);
            }
            float pitch = pose.pitch[i];
            float yaw = i == 0 ? pose.headYaw : 0.0f;
            if (pitch != 0.0f || yaw != 0.0f) {
                float[] pv = GhostPose.PIVOTS[i];
                ms.translate(pv[0], pv[1], pv[2]);
                if (yaw != 0.0f) ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
                if (pitch != 0.0f) ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
                ms.translate(-pv[0], -pv[1], -pv[2]);
            }
            parts[i] = new Matrix4f(ms.peek().getPositionMatrix());
            ms.pop();
        }
        ms.pop();

        int c = f.colour().applyAsInt(g);
        if (fillAlpha > 0.0f) {
            VertexConsumer buf = f.buffers().getBuffer(CombatLayers.glow(false));
            int fill = FxColor.multAlpha(c, fillAlpha * alpha);
            for (int i = 0; i < GhostPose.COUNT; i++) {
                float[] p = GhostPose.PARTS[i];
                CombatDraw.box(buf, parts[i], p[0], p[1], p[2], p[3], p[4], p[5], fill);
            }
        }
        if (lineAlpha > 0.0f) {
            VertexConsumer buf = f.buffers().getBuffer(CombatLayers.lines(false));
            int line = FxColor.multAlpha(c, lineAlpha * alpha);
            for (int i = 0; i < GhostPose.COUNT; i++) {
                float[] p = GhostPose.PARTS[i];
                CombatDraw.boxEdges(buf, parts[i], p[0], p[1], p[2], p[3], p[4], p[5], line);
            }
        }
    }
}
