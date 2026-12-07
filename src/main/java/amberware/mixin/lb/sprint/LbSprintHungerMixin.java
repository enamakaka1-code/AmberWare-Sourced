package amberware.mixin.lb.sprint;

import amberware.modules.impl.movement.Sprint;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.entity.player.HungerManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(HungerManager.class)
public abstract class LbSprintHungerMixin {
    @ModifyReturnValue(method = "canSprint", at = @At("RETURN"))
    private boolean amberware$ignoreHunger(boolean original) {
        return original || Sprint.shouldIgnoreHunger();
    }
}
