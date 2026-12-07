package amberware.mixin;

import amberware.modules.impl.render.Ambience;
import net.minecraft.client.color.world.BiomeColors;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeColors.class)
public class AmbienceBiomeColorsMixin {
    @Inject(method = "getGrassColor", at = @At("HEAD"), cancellable = true)
    private static void amberware$grass(BlockRenderView world, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        Ambience ambience = Ambience.getInstance();
        int colour = ambience == null ? -1 : ambience.grassColour();
        if (colour != -1) cir.setReturnValue(colour);
    }

    @Inject(method = {"getFoliageColor", "getDryFoliageColor"}, at = @At("HEAD"), cancellable = true)
    private static void amberware$foliage(BlockRenderView world, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        Ambience ambience = Ambience.getInstance();
        int colour = ambience == null ? -1 : ambience.foliageColour();
        if (colour != -1) cir.setReturnValue(colour);
    }

    @Inject(method = "getWaterColor", at = @At("HEAD"), cancellable = true)
    private static void amberware$water(BlockRenderView world, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        Ambience ambience = Ambience.getInstance();
        int colour = ambience == null ? -1 : ambience.waterColour();
        if (colour != -1) cir.setReturnValue(colour);
    }
}
