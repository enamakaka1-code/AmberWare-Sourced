package amberware.mixin.lb.noslow;

import amberware.events.api.EventManager;
import amberware.modules.impl.movement.noslow.event.PlayerFluidCollisionCheckEvent;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.fluid.Fluid;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class LbNoSlowEntityMixin {
    @Inject(method = "isSubmergedIn", at = @At("HEAD"), cancellable = true)
    private void amberware$noSlowSubmerged(TagKey<Fluid> fluidTag, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this != MinecraftClient.getInstance().player) return;

        PlayerFluidCollisionCheckEvent event = new PlayerFluidCollisionCheckEvent(fluidTag);
        EventManager.callEvent(event);
        if (event.isCancelled()) {
            cir.setReturnValue(false);
        }
    }

    @WrapWithCondition(method = "updateMovementInFluid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/Entity;setVelocity(Lnet/minecraft/util/math/Vec3d;)V"))
    private boolean amberware$noSlowFluidCurrent(Entity instance, Vec3d velocity,
                                                 @Local(argsOnly = true) TagKey<Fluid> fluidTag) {
        if ((Object) this != MinecraftClient.getInstance().player) return true;

        PlayerFluidCollisionCheckEvent event = new PlayerFluidCollisionCheckEvent(fluidTag);
        EventManager.callEvent(event);
        return !event.isCancelled();
    }
}
