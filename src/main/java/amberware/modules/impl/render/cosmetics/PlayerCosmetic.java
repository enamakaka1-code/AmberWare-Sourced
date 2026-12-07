package amberware.modules.impl.render.cosmetics;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;

public interface PlayerCosmetic {
    float visibility(PlayerEntityRenderState state);

    void render(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state,
                PlayerEntityModel model, LivingEntity entity, float alpha);
}
