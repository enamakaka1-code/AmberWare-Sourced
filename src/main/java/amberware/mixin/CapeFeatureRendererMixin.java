package amberware.mixin;

import amberware.modules.impl.render.Capes;
import amberware.modules.impl.render.capes.CapeRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.entity.feature.CapeFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CapeFeatureRenderer.class)
public abstract class CapeFeatureRendererMixin {
    @Shadow
    @Final
    private BipedEntityModel<PlayerEntityRenderState> model;

    @Shadow
    private boolean hasCustomModelForLayer(ItemStack stack, EquipmentModel.LayerType layerType) {
        throw new AssertionError();
    }

    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/client/render/entity/state/PlayerEntityRenderState;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void renderAmberCape(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                 PlayerEntityRenderState state, float limbAngle, float limbDistance, CallbackInfo ci) {
        Capes capes = Capes.getInstance();
        if (capes == null || !capes.wears(state.id)) return;

        ci.cancel();
        if (state.invisible || hasCustomModelForLayer(state.equippedChestStack, EquipmentModel.LayerType.WINGS)) return;
        CapeRenderer.render(matrices, queue, light, state, model, capes.style(),
                hasCustomModelForLayer(state.equippedChestStack, EquipmentModel.LayerType.HUMANOID));
    }
}
