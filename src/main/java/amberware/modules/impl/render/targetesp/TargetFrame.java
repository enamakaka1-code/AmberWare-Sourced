package amberware.modules.impl.render.targetesp;

import amberware.util.render.fx.FxColor;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;

import java.util.function.IntUnaryOperator;

public final class TargetFrame {
    public VertexConsumerProvider.Immediate buffers;
    public MatrixStack matrices;
    public double x, y, z;
    public float width, height;
    public float alpha;
    public float hurt;
    public float lock;
    public float health;
    public boolean walls;
    public float quality;
    public float time;
    public float dt;
    public double selfX, selfY, selfZ;
    public IntUnaryOperator palette;

    public int colour(int index) {
        return palette.applyAsInt(index);
    }

    public int colour(int index, float a) {
        return FxColor.multAlpha(palette.applyAsInt(index), a * alpha);
    }

    public int count(int base) {
        return Math.max(1, Math.round(base * quality));
    }
}
