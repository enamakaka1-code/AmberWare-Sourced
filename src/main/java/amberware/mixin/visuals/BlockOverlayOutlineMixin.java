package amberware.mixin.visuals;

import amberware.modules.impl.render.BlockOverlay;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class BlockOverlayOutlineMixin {
    @Inject(method = "renderTargetBlockOutline", at = @At("HEAD"), cancellable = true, require = 0)
    private void amberware$hideBlockOutline(VertexConsumerProvider.Immediate immediate, MatrixStack matrices, boolean translucent,
                                            WorldRenderState state, CallbackInfo ci) {
        BlockOverlay overlay;
        try {
            overlay = BlockOverlay.getInstance();
        } catch (RuntimeException notRegistered) {
            return;
        }
        if (overlay != null && overlay.hidesVanillaOutline()) ci.cancel();
    }
}
