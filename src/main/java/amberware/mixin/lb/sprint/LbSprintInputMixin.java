package amberware.mixin.lb.sprint;

import amberware.modules.impl.movement.Sprint;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.input.Input;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Input.class)
public abstract class LbSprintInputMixin {
    @Shadow
    protected Vec2f movementVector;

    @ModifyReturnValue(method = "hasForwardMovement", at = @At("RETURN"))
    private boolean amberware$omnidirectionalSprint(boolean original) {
        if (Sprint.shouldSprintOmnidirectional()) {
            return Math.abs(movementVector.x) > 1.0E-5F || Math.abs(movementVector.y) > 1.0E-5F;
        }

        return original;
    }
}
