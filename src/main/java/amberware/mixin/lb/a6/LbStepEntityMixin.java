package amberware.mixin.lb.a6;

import amberware.events.api.EventManager;
import amberware.modules.impl.movement.step.event.LbPlayerStepEvent;
import amberware.modules.impl.movement.step.event.LbPlayerStepSuccessEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class LbStepEntityMixin {
    @Unique
    private boolean amberware$isLocalPlayer() {
        return (Object) this == MinecraftClient.getInstance().player;
    }

    @ModifyExpressionValue(method = "adjustMovementForCollisions(Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/Vec3d;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getStepHeight()F"))
    private float amberware$lbStepHeight(float original) {
        if (!amberware$isLocalPlayer()) return original;
        LbPlayerStepEvent event = new LbPlayerStepEvent(original);
        EventManager.callEvent(event);
        return event.getHeight();
    }

    @Inject(method = "adjustMovementForCollisions(Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/Vec3d;",
            at = @At(value = "RETURN", ordinal = 0), cancellable = true)
    private void amberware$lbStepSuccess(Vec3d movement, CallbackInfoReturnable<Vec3d> cir) {
        if (!amberware$isLocalPlayer()) return;
        LbPlayerStepSuccessEvent event = new LbPlayerStepSuccessEvent(movement, cir.getReturnValue());
        EventManager.callEvent(event);
        cir.setReturnValue(event.getAdjustedVec());
    }
}
