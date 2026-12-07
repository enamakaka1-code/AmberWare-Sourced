package amberware.mixin.lb.knockback;

import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayerEntity.class)
public interface LbLocalPlayerAccessor {
    @Accessor("lastSprinting")
    boolean amberware$getLastSprinting();

    @Accessor("lastSprinting")
    void amberware$setLastSprinting(boolean lastSprinting);
}
