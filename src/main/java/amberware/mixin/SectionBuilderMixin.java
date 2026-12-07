package amberware.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.chunk.SectionBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import amberware.modules.impl.render.Drugs;

@Mixin(SectionBuilder.class)
public class SectionBuilderMixin {
    @WrapOperation(method = "build", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/block/BlockState;getRenderType()Lnet/minecraft/block/BlockRenderType;"))
    private BlockRenderType amberware$hideReplacedPlants(BlockState state, Operation<BlockRenderType> original) {
        if (Drugs.hidesVanillaPlants() && Drugs.isReplacedPlant(state)) {
            return BlockRenderType.INVISIBLE;
        }
        return original.call(state);
    }
}
