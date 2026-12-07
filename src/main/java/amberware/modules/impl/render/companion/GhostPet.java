package amberware.modules.impl.render.companion;

import amberware.modules.impl.render.ambientfx.AmbientDraw;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

public final class GhostPet implements Pet {
    private static final float PX = 1f / 32f;

    @Override
    public float height() {
        return 22f * PX;
    }

    @Override
    public float hover() {
        return 0.45f;
    }

    @Override
    public void draw(VertexConsumerProvider.Immediate immediate, MatrixStack m, Pose p) {
        int sheet = p.body() == 0 ? 0xFFE8ECFF : p.body();
        float t = p.time();
        m.push();
        m.translate(0f, MathHelper.sin(t * 2.1f) * 0.06f, 0f);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-12f * p.walk()));
        m.scale(PX, PX, PX);
        Matrix4f body = m.peek().getPositionMatrix();

        VertexConsumer glass = immediate.getBuffer(AmbientDraw.blended());
        int a = 190;
        VoxelKit.box(glass, body, -6f, 6f, -5f, 6f, 18f, 5f, sheet, 1f, a);
        VoxelKit.box(glass, body, -5f, 18f, -4f, 5f, 21f, 4f, sheet, 1f, a);
        VoxelKit.box(glass, body, -3f, 21f, -2.5f, 3f, 22.5f, 2.5f, sheet, 1f, a);
        for (int i = 0; i < 4; i++) {
            float x0 = -6f + i * 3f;
            float drop = 2f + 2f * (0.5f + 0.5f * MathHelper.sin(t * 4f + i * 1.7f));
            VoxelKit.box(glass, body, x0, 6f - drop, -5f, x0 + 3f, 6f, 5f, sheet, 1f, a);
        }
        float wave = MathHelper.sin(t * 3f) * 10f + 25f * p.walk();
        arm(glass, m, -6f, wave, sheet, a);
        arm(glass, m, 6f, -wave, sheet, a);

        VertexConsumer solid = immediate.getBuffer(AmbientDraw.solid());
        boolean blink = (t % 3.9f) < 0.12f;
        float ey0 = blink ? 15.2f : 14f, ey1 = blink ? 15.6f : 17f;
        VoxelKit.box(solid, body, -3.4f, ey0, -5.3f, -1.4f, ey1, -5f, VoxelKit.EYE, 1f);
        VoxelKit.box(solid, body, 1.4f, ey0, -5.3f, 3.4f, ey1, -5f, VoxelKit.EYE, 1f);
        VoxelKit.box(solid, body, -1f, 11f, -5.3f, 1f, 12.6f, -5f, VoxelKit.EYE, 1f);
        VoxelKit.accessory(solid, body, p.accessory(), p.accent(), 1f, 22.5f, 5f, -5f, 12f);
        m.pop();
    }

    private static void arm(VertexConsumer buf, MatrixStack m, float x, float roll, int c, int a) {
        m.push();
        m.scale(PX, PX, PX);
        m.translate(x, 13f, 0f);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
        float x0 = x < 0 ? -4f : 0f;
        VoxelKit.box(buf, m.peek().getPositionMatrix(), x0, -1.5f, -1.5f, x0 + 4f, 1.5f, 1.5f, c, 1f, a);
        m.pop();
    }
}
