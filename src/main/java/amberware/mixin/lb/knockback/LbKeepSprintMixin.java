package amberware.mixin.lb.knockback;

import amberware.modules.impl.combat.KeepSprint;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerEntity.class)
public abstract class LbKeepSprintMixin {
    @Unique
    private boolean amberware$isClientPlayer() {
        return (Object) this == MinecraftClient.getInstance().player;
    }

    @WrapOperation(method = "knockbackTarget", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/Vec3d;multiply(DDD)Lnet/minecraft/util/math/Vec3d;"))
    private Vec3d amberware$keepSprintMotion(Vec3d instance, double x, double y, double z, Operation<Vec3d> original) {
        KeepSprint keepSprint = KeepSprint.getInstance();
        if (amberware$isClientPlayer() && keepSprint != null && keepSprint.running()) {
            double motion = keepSprint.getMotion();
            return original.call(instance, motion, y, motion);
        }
        return original.call(instance, x, y, z);
    }

    @WrapWithCondition(method = "knockbackTarget", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerEntity;setSprinting(Z)V", ordinal = 0))
    private boolean amberware$keepSprintState(PlayerEntity instance, boolean sprinting) {
        KeepSprint keepSprint = KeepSprint.getInstance();
        if (amberware$isClientPlayer() && keepSprint != null) {
            keepSprint.sprinting = sprinting;
            return !keepSprint.running() || sprinting;
        }
        return true;
    }

    @ModifyExpressionValue(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerEntity;isSprinting()Z"))
    private boolean amberware$keepSprintAttack(boolean original) {
        KeepSprint keepSprint = KeepSprint.getInstance();
        if (amberware$isClientPlayer() && keepSprint != null && keepSprint.running()) {
            return keepSprint.sprinting;
        }
        return original;
    }
}
