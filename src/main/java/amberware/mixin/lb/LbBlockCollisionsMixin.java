package amberware.mixin.lb;

import amberware.events.api.EventManager;
import amberware.lb.event.LbBlockShapeEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockCollisionSpliterator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockCollisionSpliterator.class)
public abstract class LbBlockCollisionsMixin {
    @Shadow
    @Final
    private BlockPos.Mutable pos;

    @ModifyExpressionValue(method = "computeNext", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/block/ShapeContext;getCollisionShape(Lnet/minecraft/block/BlockState;Lnet/minecraft/world/CollisionView;Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/util/shape/VoxelShape;"))
    private VoxelShape amberware$lbBlockShape(VoxelShape original, @Local BlockState state) {
        if (MinecraftClient.getInstance().player == null) return original;
        LbBlockShapeEvent event = new LbBlockShapeEvent(state, pos.toImmutable(), original);
        EventManager.callEvent(event);
        return event.getShape();
    }
}
