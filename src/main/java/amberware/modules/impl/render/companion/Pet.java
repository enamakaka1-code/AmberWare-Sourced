package amberware.modules.impl.render.companion;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;

public interface Pet {
    record Pose(float walk, float cycle, float breath, float light, float time, String accessory, int accent, int body) {}

    void draw(VertexConsumerProvider.Immediate immediate, MatrixStack m, Pose pose);

    float height();

    default float hover() {
        return 0f;
    }
}
