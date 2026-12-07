package amberware.mixin.lb.criticals;

import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayerEntity.class)
public interface LbCritPlayerAccessor {
    @Accessor("lastSprinting")
    boolean amberware$critLastSprinting();

    @Accessor("lastSprinting")
    void amberware$critSetLastSprinting(boolean lastSprinting);
}
