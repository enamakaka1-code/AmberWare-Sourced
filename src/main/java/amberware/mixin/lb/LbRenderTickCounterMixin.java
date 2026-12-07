package amberware.mixin.lb;

import amberware.lb.LbTimer;
import net.minecraft.client.render.RenderTickCounter;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderTickCounter.Dynamic.class)
public abstract class LbRenderTickCounterMixin {
    @Shadow
    private float dynamicDeltaTicks;

    @Inject(method = "beginRenderTick(J)I", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/render/RenderTickCounter$Dynamic;dynamicDeltaTicks:F",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void amberware$lbTimer(long timeMillis, CallbackInfoReturnable<Integer> cir) {
        float speed = LbTimer.speed();
        if (speed != 1f) dynamicDeltaTicks *= speed;
    }
}
