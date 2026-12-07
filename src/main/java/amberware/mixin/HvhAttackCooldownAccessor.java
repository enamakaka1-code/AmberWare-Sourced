package amberware.mixin;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftClient.class)
public interface HvhAttackCooldownAccessor {
    @Accessor("attackCooldown")
    void amberware$setAttackCooldown(int attackCooldown);
}
