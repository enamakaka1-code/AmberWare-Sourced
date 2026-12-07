package amberware.modules.impl.render.companion;

import amberware.modules.impl.render.ambientfx.AmbientDraw;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

public final class PenguinPet implements Pet {
    private static final float PX = 1f / 32f;
    private static final int DARK = 0xFF23242C;
    private static final int ORANGE = 0xFFF5A524;

    @Override
    public float height() {
        return 23f * PX;
    }

    @Override
    public void draw(VertexConsumerProvider.Immediate immediate, MatrixStack m, Pose p) {
        VertexConsumer buf = immediate.getBuffer(AmbientDraw.solid());
        float step = MathHelper.sin(p.cycle());
        float walk = p.walk(), light = p.light();
        m.push();
        m.scale(PX, PX, PX);
        m.translate(0f, Math.abs(step) * 0.8f * walk, 0f);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(step * 7f * walk));

        Matrix4f feet = m.peek().getPositionMatrix();
        VoxelKit.box(buf, feet, -4f, Math.max(0f, step) * 1.2f * walk, -6f + step * 2f * walk,
                -1f, 1.6f + Math.max(0f, step) * 1.2f * walk, 1f + step * 2f * walk, ORANGE, light);
        VoxelKit.box(buf, feet, 1f, Math.max(0f, -step) * 1.2f * walk, -6f - step * 2f * walk,
                4f, 1.6f + Math.max(0f, -step) * 1.2f * walk, 1f - step * 2f * walk, ORANGE, light);

        m.push();
        m.scale(1f, p.breath(), 1f);
        Matrix4f body = m.peek().getPositionMatrix();
        int dark = p.body() == 0 ? DARK : p.body();
        VoxelKit.box(buf, body, -5f, 2f, -4f, 5f, 14f, 4f, dark, light);
        VoxelKit.box(buf, body, -3.5f, 3f, -4.4f, 3.5f, 12.5f, -3.9f, VoxelKit.WHITE, light);
        VoxelKit.box(buf, body, -2f, 2f, 4f, 2f, 4f, 5.5f, dark, light);
        VoxelKit.box(buf, body, -4.5f, 14f, -4f, 4.5f, 22f, 4f, dark, light);
        VoxelKit.box(buf, body, -3.5f, 15f, -4.4f, 3.5f, 20f, -3.9f, VoxelKit.WHITE, light);
        blinkEyes(buf, body, p.time(), light);
        VoxelKit.box(buf, body, -1.2f, 15.2f, -6.5f, 1.2f, 16.8f, -4.3f, ORANGE, light);
        VoxelKit.accessory(buf, body, p.accessory(), p.accent(), light, 22f, 4.5f, -4.5f, 13.6f);

        float flap = 10f + 22f * walk * Math.abs(step);
        flipper(buf, m, -5.5f, flap, step * 18f * walk, dark, light);
        flipper(buf, m, 5.5f, -flap, -step * 18f * walk, dark, light);
        m.pop();
        m.pop();
    }

    private static void blinkEyes(VertexConsumer buf, Matrix4f body, float time, float light) {
        boolean blink = (time % 4.2f) < 0.12f;
        float y0 = blink ? 17.8f : 17.2f, y1 = blink ? 18.2f : 18.8f;
        VoxelKit.box(buf, body, -2.6f, y0, -4.7f, -1.2f, y1, -4.3f, VoxelKit.EYE, light);
        VoxelKit.box(buf, body, 1.2f, y0, -4.7f, 2.6f, y1, -4.3f, VoxelKit.EYE, light);
    }

    private static void flipper(VertexConsumer buf, MatrixStack m, float pivotX, float roll, float swing, int c, float light) {
        m.push();
        m.translate(pivotX, 13f, 0f);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(swing));
        float x0 = pivotX < 0 ? -1.6f : 0f;
        VoxelKit.box(buf, m.peek().getPositionMatrix(), x0, -8f, -2.5f, x0 + 1.6f, 0f, 2.5f, c, light);
        m.pop();
    }
}
