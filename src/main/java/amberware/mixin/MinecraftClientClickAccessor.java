package amberware.mixin;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftClient.class)
public interface MinecraftClientClickAccessor {
    @Accessor("itemUseCooldown")
    int amberware$getItemUseCooldown();

    @Accessor("attackCooldown")
    int amberware$getAttackCooldown();
}
