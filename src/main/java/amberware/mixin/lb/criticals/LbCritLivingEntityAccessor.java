package amberware.mixin.lb.criticals;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LbCritLivingEntityAccessor {
    @Accessor("ticksSinceLastAttack")
    int amberware$critTicksSinceLastAttack();
}
