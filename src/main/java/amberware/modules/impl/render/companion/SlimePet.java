package amberware.modules.impl.render.companion;

import amberware.modules.impl.render.ambientfx.AmbientDraw;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

public final class SlimePet implements Pet {
    private static final float PX = 1f / 32f;

    @Override
    public float height() {
        return 16f * PX;
    }

    @Override
    public void draw(VertexConsumerProvider.Immediate immediate, MatrixStack m, Pose p) {
        int jelly = p.body() == 0 ? 0xFF6EE7A8 : p.body();
        float hop = Math.abs(MathHelper.sin(p.cycle() * 0.5f));
        float lift = hop * 7f * p.walk();
        float squash = p.walk() > 0.05f ? 1f + (0.25f - hop) * 0.5f * p.walk() : 1f + (p.breath() - 1f) * 3f;
        float sx = 1f / (float) Math.sqrt(Math.max(0.5f, squash)), sy = squash;

        m.push();
        m.scale(PX, PX, PX);
        m.translate(0f, lift, 0f);
        m.scale(sx, sy, sx);
        Matrix4f body = m.peek().getPositionMatrix();

        VertexConsumer solid = immediate.getBuffer(AmbientDraw.solid());
        int core = darker(jelly, 0.55f);
        VoxelKit.box(solid, body, -3f, 3f, -3f, 3f, 9f, 3f, core, p.light());
        boolean blink = (p.time() % 3.6f) < 0.12f;
        float ey0 = blink ? 10.6f : 9.8f, ey1 = blink ? 11f : 12.2f;
        VoxelKit.box(solid, body, -4.2f, ey0, -8.2f, -1.8f, ey1, -7.9f, VoxelKit.EYE, p.light());
        VoxelKit.box(solid, body, 1.8f, ey0, -8.2f, 4.2f, ey1, -7.9f, VoxelKit.EYE, p.light());
        VoxelKit.box(solid, body, -1.2f, 5.6f, -8.2f, 1.2f, 6.4f, -7.9f, darker(jelly, 0.3f), p.light());
        VoxelKit.accessory(solid, body, p.accessory(), p.accent(), p.light(), 16f, 8f, -8f, 4f);

        VertexConsumer glass = immediate.getBuffer(AmbientDraw.blended());
        VoxelKit.box(glass, body, -8f, 0f, -8f, 8f, 16f, 8f, jelly, p.light(), 120);
        m.pop();
    }

    private static int darker(int c, float k) {
        return 0xFF000000 | (int) ((c >> 16 & 0xFF) * k) << 16 | (int) ((c >> 8 & 0xFF) * k) << 8 | (int) ((c & 0xFF) * k);
    }
}
