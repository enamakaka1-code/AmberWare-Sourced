package amberware.mixin.lb.a6;

import amberware.events.api.EventManager;
import amberware.modules.impl.movement.step.event.LbAllowAutoJumpEvent;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPlayerEntity.class)
public abstract class LbAutoJumpMixin {
    @ModifyReturnValue(method = "isAutoJumpEnabled", at = @At("RETURN"))
    private boolean amberware$lbAllowAutoJump(boolean original) {
        LbAllowAutoJumpEvent event = new LbAllowAutoJumpEvent(original);
        EventManager.callEvent(event);
        return event.isAllowed();
    }
}
