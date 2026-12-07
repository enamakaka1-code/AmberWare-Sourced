package amberware.mixin;

import amberware.modules.impl.render.Ambience;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRendering.class)
public class AmbienceSkyMixin {
    @Inject(method = "updateRenderState", at = @At("TAIL"))
    private void amberware$endSky(ClientWorld world, float tickDelta, Camera camera, SkyRenderState state, CallbackInfo ci) {
        Ambience ambience = Ambience.getInstance();
        if (ambience != null && ambience.wantsEndSky()) {
            state.skybox = DimensionType.Skybox.END;
        }
    }
}
