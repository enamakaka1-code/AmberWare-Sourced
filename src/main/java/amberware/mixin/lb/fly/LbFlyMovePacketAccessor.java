package amberware.mixin.lb.fly;

import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerMoveC2SPacket.class)
public interface LbFlyMovePacketAccessor {
    @Accessor("y")
    double amberware$flyGetY();

    @Mutable
    @Accessor("y")
    void amberware$flySetY(double y);

    @Mutable
    @Accessor("onGround")
    void amberware$flySetOnGround(boolean onGround);
}
