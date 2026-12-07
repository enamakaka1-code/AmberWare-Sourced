package amberware.mixin.lb.hitbox;

import amberware.modules.impl.combat.Hitbox;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ProjectileUtil.class)
public abstract class LbHitboxProjectileUtilMixin {
    @ModifyExpressionValue(
            method = "collectPiercingCollisions(Lnet/minecraft/entity/Entity;Lnet/minecraft/component/type/AttackRangeComponent;Ljava/util/function/Predicate;Lnet/minecraft/world/RaycastContext$ShapeType;)Lcom/mojang/datafixers/util/Either;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/component/type/AttackRangeComponent;hitboxMargin()F")
    )
    private static float amberware$hitboxComponentMargin(float original, @Local(argsOnly = true) Entity attacker) {
        return Hitbox.componentMargin(attacker, original);
    }
}
