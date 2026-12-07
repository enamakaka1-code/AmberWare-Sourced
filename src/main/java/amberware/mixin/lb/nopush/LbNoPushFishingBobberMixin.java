package amberware.mixin.lb.nopush;

import amberware.modules.impl.movement.NoPush;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FishingBobberEntity.class)
public abstract class LbNoPushFishingBobberMixin {
    @WrapWithCondition(method = "handleStatus", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/projectile/FishingBobberEntity;pullHookedEntity(Lnet/minecraft/entity/Entity;)V"))
    private boolean amberware$noPushByFishingRod(FishingBobberEntity instance, Entity entity) {
        return entity != MinecraftClient.getInstance().player || NoPush.canPush(NoPush.FISHING_ROD);
    }
}
