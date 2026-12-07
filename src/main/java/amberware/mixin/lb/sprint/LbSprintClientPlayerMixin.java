package amberware.mixin.lb.sprint;

import amberware.modules.impl.movement.Sprint;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.network.ClientPlayerEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerEntity.class)
public abstract class LbSprintClientPlayerMixin {
    @ModifyExpressionValue(method = "canStartSprinting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/input/Input;hasForwardMovement()Z"))
    private boolean amberware$omnidirectionalWalking(boolean original) {
        if (!Sprint.shouldSprintOmnidirectional()) {
            return original;
        }

        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        float movementForward = self.input.getMovementInput().y;
        float movementSideways = self.input.getMovementInput().x;
        boolean hasMovement = Math.abs(movementForward) > 1.0E-5F || Math.abs(movementSideways) > 1.0E-5F;
        boolean isWalking = (double) Math.abs(movementForward) >= 0.8 || (double) Math.abs(movementSideways) >= 0.8;
        return self.isSubmergedInWater() ? hasMovement : isWalking;
    }

    @ModifyExpressionValue(method = "shouldStopSprinting", at = @At(value = "FIELD", target = "Lnet/minecraft/client/network/ClientPlayerEntity;horizontalCollision:Z", opcode = Opcodes.GETFIELD))
    private boolean amberware$ignoreCollision(boolean original) {
        return !Sprint.shouldIgnoreCollision() && original;
    }

    @Inject(method = "shouldStopSprinting", at = @At("RETURN"))
    private void amberware$markStopCheck(CallbackInfoReturnable<Boolean> cir) {
        Sprint.onVanillaStopCheck();
    }
}
