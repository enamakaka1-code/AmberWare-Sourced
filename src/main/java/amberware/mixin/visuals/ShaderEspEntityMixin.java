package amberware.mixin.visuals;

import amberware.modules.impl.render.ShaderEsp;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class ShaderEspEntityMixin {
    @Inject(method = "isGlowing", at = @At("RETURN"), cancellable = true)
    private void amberware$shaderEspGlow(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && ShaderEsp.active() && ShaderEsp.isTarget((Entity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getTeamColorValue", at = @At("HEAD"), cancellable = true)
    private void amberware$shaderEspMaskColor(CallbackInfoReturnable<Integer> cir) {
        Entity self = (Entity) (Object) this;
        if (ShaderEsp.active() && ShaderEsp.isTarget(self)) {
            cir.setReturnValue(ShaderEsp.maskColor(self));
        }
    }
}
