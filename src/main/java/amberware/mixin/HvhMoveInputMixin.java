package amberware.mixin;

import amberware.modules.impl.hvh.Omnisprint;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.input.Input;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Input.class)
public abstract class HvhMoveInputMixin {
    @ModifyReturnValue(method = "hasForwardMovement", at = @At("RETURN"))
    private boolean amberware$hvhOmnisprint(boolean original) {
        if (original || !Omnisprint.active()) return original;
        Vec2f movement = ((Input) (Object) this).getMovementInput();
        return Math.abs(movement.x) > 1.0E-5F || Math.abs(movement.y) > 1.0E-5F;
    }
}
