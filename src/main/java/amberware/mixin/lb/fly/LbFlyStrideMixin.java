package amberware.mixin.lb.fly;

import amberware.events.api.EventManager;
import amberware.modules.impl.movement.fly.event.FlyStrideEvent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerLikeState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerLikeState.class)
public abstract class LbFlyStrideMixin {
    @Shadow
    private float movement;

    @Inject(method = "tickMovement", at = @At("RETURN"))
    private void amberware$flyStride(float stride, CallbackInfo ci) {
        var player = MinecraftClient.getInstance().player;
        if (player == null || player.getState() != (Object) this) return;
        FlyStrideEvent event = new FlyStrideEvent(this.movement);
        EventManager.callEvent(event);
        this.movement = event.getStrideForce();
    }
}
