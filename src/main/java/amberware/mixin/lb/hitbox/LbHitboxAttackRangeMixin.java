package amberware.mixin.lb.hitbox;

import amberware.modules.impl.combat.Hitbox;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.component.type.AttackRangeComponent;
import net.minecraft.entity.LivingEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AttackRangeComponent.class)
public abstract class LbHitboxAttackRangeMixin {
    @ModifyExpressionValue(
            method = "isWithinRange(Lnet/minecraft/entity/LivingEntity;Ljava/util/function/ToDoubleFunction;D)Z",
            at = @At(value = "FIELD", target = "Lnet/minecraft/component/type/AttackRangeComponent;hitboxMargin:F", opcode = Opcodes.GETFIELD)
    )
    private float amberware$hitboxRangeMargin(float original, @Local(argsOnly = true) LivingEntity attacker) {
        return Hitbox.componentMargin(attacker, original);
    }
}
