package amberware.mixin.lb.noslow;

import amberware.events.api.EventManager;
import amberware.modules.impl.movement.noslow.event.FluidPushEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.fluid.FlowableFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FlowableFluid.class)
public abstract class LbNoSlowFlowableFluidMixin {
    @ModifyExpressionValue(method = "getVelocity", at = @At(value = "INVOKE", target = "Ljava/util/Iterator;hasNext()Z",
            ordinal = 0, remap = false))
    private boolean amberware$noSlowFluidPush(boolean original) {
        if (!original) {
            return false;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || !mc.isOnThread()) {
            return true;
        }

        FluidPushEvent event = new FluidPushEvent();
        EventManager.callEvent(event);
        return !event.isCancelled();
    }
}
