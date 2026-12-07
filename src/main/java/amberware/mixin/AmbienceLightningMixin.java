package amberware.mixin;

import amberware.modules.impl.render.Ambience;
import net.minecraft.client.render.entity.LightningEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LightningEntityRenderer.class)
public class AmbienceLightningMixin {
    @ModifyVariable(method = "drawBranch", at = @At("HEAD"), argsOnly = true, index = 7)
    private static float amberware$red(float red) {
        float[] rgb = amberware$colour();
        return rgb == null ? red : rgb[0];
    }

    @ModifyVariable(method = "drawBranch", at = @At("HEAD"), argsOnly = true, index = 8)
    private static float amberware$green(float green) {
        float[] rgb = amberware$colour();
        return rgb == null ? green : rgb[1];
    }

    @ModifyVariable(method = "drawBranch", at = @At("HEAD"), argsOnly = true, index = 9)
    private static float amberware$blue(float blue) {
        float[] rgb = amberware$colour();
        return rgb == null ? blue : rgb[2];
    }

    @Unique
    private static float[] amberware$colour() {
        Ambience ambience = Ambience.getInstance();
        return ambience == null ? null : ambience.lightningRgb();
    }
}
