package amberware.mixin.lb.noslow;

import amberware.modules.impl.movement.noslow.NoSlow;
import net.minecraft.block.BlockState;
import net.minecraft.block.PowderSnowBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCollisionHandler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PowderSnowBlock.class)
public abstract class LbNoSlowPowderSnowMixin {
    @Inject(method = "onEntityCollision", at = @At("HEAD"), cancellable = true)
    private void amberware$noSlowPowderSnow(BlockState state, World world, BlockPos pos, Entity entity,
                                            EntityCollisionHandler handler, boolean bl, CallbackInfo ci) {
        if (entity != MinecraftClient.getInstance().player) return;
        NoSlow noSlow = NoSlow.getInstance();
        if (noSlow == null || !noSlow.powderSnow.runningNow()) return;

        ci.cancel();

        float multiplier = noSlow.powderSnow.multiplier.getValue();
        Vec3d velocity = entity.getVelocity();
        entity.setVelocity(velocity.x * multiplier, velocity.y, velocity.z * multiplier);
    }
}
