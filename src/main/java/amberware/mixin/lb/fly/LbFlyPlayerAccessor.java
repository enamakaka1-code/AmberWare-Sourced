package amberware.mixin.lb.fly;

import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayerEntity.class)
public interface LbFlyPlayerAccessor {
    @Accessor("lastYClient")
    double amberware$flyGetLastYClient();
}
