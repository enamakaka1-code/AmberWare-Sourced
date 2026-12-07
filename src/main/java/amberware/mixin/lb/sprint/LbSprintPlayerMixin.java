package amberware.mixin.lb.sprint;

import amberware.modules.impl.movement.Sprint;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntity.class)
public abstract class LbSprintPlayerMixin {
    @Inject(method = "hasBlindnessEffect", at = @At("HEAD"), cancellable = true)
    private void amberware$ignoreBlindness(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this == MinecraftClient.getInstance().player && Sprint.shouldIgnoreBlindness()) {
            cir.setReturnValue(false);
        }
    }
}
