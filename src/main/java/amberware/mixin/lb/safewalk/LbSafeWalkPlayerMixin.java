package amberware.mixin.lb.safewalk;

import amberware.events.api.EventManager;
import amberware.modules.impl.movement.safewalk.event.LbPlayerSafeWalkEvent;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerEntity.class)
public abstract class LbSafeWalkPlayerMixin {
    @ModifyReturnValue(method = "clipAtLedge", at = @At("RETURN"))
    private boolean amberware$safeWalk(boolean original) {
        if ((Object) this != MinecraftClient.getInstance().player) {
            return original;
        }

        LbPlayerSafeWalkEvent event = new LbPlayerSafeWalkEvent();
        EventManager.callEvent(event);
        return original || event.isSafeWalk();
    }
}
