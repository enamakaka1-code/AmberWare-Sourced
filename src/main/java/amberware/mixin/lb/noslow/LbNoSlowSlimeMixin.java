package amberware.mixin.lb.noslow;

import amberware.modules.impl.movement.noslow.NoSlow;
import net.minecraft.block.BlockState;
import net.minecraft.block.SlimeBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlimeBlock.class)
public abstract class LbNoSlowSlimeMixin {
    @Unique
    private static boolean amberware$noSlowSlime(Entity entity) {
        if (entity != MinecraftClient.getInstance().player) return false;
        NoSlow noSlow = NoSlow.getInstance();
        return noSlow != null && noSlow.slime.runningNow();
    }

    @Inject(method = "onSteppedOn", at = @At("HEAD"), cancellable = true)
    private void amberware$noSlowSlimeStep(World world, BlockPos pos, BlockState state, Entity entity, CallbackInfo ci) {
        if (amberware$noSlowSlime(entity)) {
            ci.cancel();
        }
    }

    @Inject(method = "onEntityLand", at = @At("HEAD"), cancellable = true)
    private void amberware$noSlowSlimeBounce(BlockView world, Entity entity, CallbackInfo ci) {
        if (amberware$noSlowSlime(entity)) {
            ci.cancel();
            entity.setVelocity(entity.getVelocity().multiply(1.0, 0.0, 1.0));
        }
    }
}
