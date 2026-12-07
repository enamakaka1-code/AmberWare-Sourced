package amberware.mixin.lb;

import amberware.events.api.EventManager;
import amberware.lb.event.LbAttackEntityEvent;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class LbInteractionManagerMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"), cancellable = true)
    private void amberware$lbAttack(PlayerEntity player, Entity target, CallbackInfo ci) {
        LbAttackEntityEvent event = new LbAttackEntityEvent(target);
        EventManager.callEvent(event);
        if (event.isCancelled()) ci.cancel();
    }
}
