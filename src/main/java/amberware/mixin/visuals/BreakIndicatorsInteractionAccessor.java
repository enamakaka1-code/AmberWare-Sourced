package amberware.mixin.visuals;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayerInteractionManager.class)
public interface BreakIndicatorsInteractionAccessor {
    @Accessor("currentBreakingPos")
    BlockPos amberware$getBreakingPos();

    @Accessor("currentBreakingProgress")
    float amberware$getBreakingProgress();
}
