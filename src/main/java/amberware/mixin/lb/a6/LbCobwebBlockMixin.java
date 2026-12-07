package amberware.mixin.lb.a6;

import amberware.modules.impl.movement.noweb.NoWeb;
import net.minecraft.block.BlockState;
import net.minecraft.block.CobwebBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCollisionHandler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CobwebBlock.class)
public abstract class LbCobwebBlockMixin {
    @Inject(method = "onEntityCollision", at = @At("HEAD"), cancellable = true)
    private void amberware$lbNoWeb(BlockState state, World world, BlockPos pos, Entity entity, EntityCollisionHandler handler,
                                   boolean bl, CallbackInfo ci) {
        if (entity == MinecraftClient.getInstance().player && NoWeb.handleEntityCollision(pos)) ci.cancel();
    }
}
