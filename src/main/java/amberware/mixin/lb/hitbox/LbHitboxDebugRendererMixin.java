package amberware.mixin.lb.hitbox;

import amberware.modules.impl.combat.Hitbox;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.render.debug.EntityHitboxDebugRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityHitboxDebugRenderer.class)
public abstract class LbHitboxDebugRendererMixin {
    @ModifyExpressionValue(
            method = "drawHitbox",
            at = {
                    @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getBoundingBox()Lnet/minecraft/util/math/Box;"),
                    @At(value = "INVOKE", target = "Lnet/minecraft/entity/boss/dragon/EnderDragonPart;getBoundingBox()Lnet/minecraft/util/math/Box;")
            }
    )
    private Box amberware$hitboxDebugBox(Box original, @Local(argsOnly = true) Entity entity) {
        return Hitbox.debugBox(entity, original);
    }
}
