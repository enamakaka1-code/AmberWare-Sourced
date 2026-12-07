package amberware.mixin.lb.noslow;

import amberware.modules.impl.movement.noslow.NoSlow;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPlayerEntity.class)
public abstract class LbNoSlowClientPlayerMixin {
    @ModifyExpressionValue(method = "isBlockedFromSprinting", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z"))
    private boolean amberware$noSlowSprint(boolean original) {
        if (NoSlow.isRunning()) {
            return false;
        }

        return original;
    }
}
