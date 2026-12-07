package amberware.mixin;

import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.render.CloudRenderer;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import amberware.modules.impl.render.Celestial;
import amberware.modules.impl.render.RealisticSkies;

@Mixin(CloudRenderer.class)
public class CloudRendererMixin {
    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void amberware$hideClouds(int color, CloudRenderMode mode, float height, Vec3d cameraPos,
                                      long time, float alpha, CallbackInfo ci) {
        if (Celestial.hidesClouds() || RealisticSkies.hidesClouds()) {
            ci.cancel();
        }
    }
}
