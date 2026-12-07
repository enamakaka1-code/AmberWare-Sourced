package amberware.mixin.lb;

import amberware.events.api.EventManager;
import amberware.lb.event.LbBlockSlipperinessEvent;
import amberware.lb.event.LbBlockVelocityMultiplierEvent;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Block.class)
public abstract class LbBlockMixin {
    @ModifyReturnValue(method = "getVelocityMultiplier", at = @At("RETURN"))
    private float amberware$lbVelocityMultiplier(float original) {
        if (MinecraftClient.getInstance().player == null) return original;
        LbBlockVelocityMultiplierEvent event = new LbBlockVelocityMultiplierEvent((Block) (Object) this, original);
        EventManager.callEvent(event);
        return event.getMultiplier();
    }

    @ModifyReturnValue(method = "getSlipperiness", at = @At("RETURN"))
    private float amberware$lbSlipperiness(float original) {
        if (MinecraftClient.getInstance().player == null) return original;
        LbBlockSlipperinessEvent event = new LbBlockSlipperinessEvent((Block) (Object) this, original);
        EventManager.callEvent(event);
        return event.getSlipperiness();
    }
}
