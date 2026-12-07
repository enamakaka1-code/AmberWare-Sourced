package amberware.mixin.lb.nopush;

import amberware.modules.impl.movement.NoPush;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ClientWorld.class)
public abstract class LbNoPushClientWorldMixin {
    @Inject(method = "getCrammedEntities", at = @At("HEAD"), cancellable = true)
    private void amberware$noPushByEntities(Entity pusher, Box box, CallbackInfoReturnable<List<Entity>> cir) {
        if (!NoPush.canPush(NoPush.ENTITIES)) {
            cir.setReturnValue(List.of());
        }
    }
}
