package amberware.mixin.lb.hitbox;

import amberware.modules.impl.combat.Hitbox;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class LbHitboxEntityMixin {
    @ModifyReturnValue(method = "getTargetingMargin", at = @At("RETURN"))
    private float amberware$hitboxMargin(float original) {
        return Hitbox.margin((Entity) (Object) this, original);
    }
}
