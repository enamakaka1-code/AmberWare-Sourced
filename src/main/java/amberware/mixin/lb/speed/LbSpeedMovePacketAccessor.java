package amberware.mixin.lb.speed;

import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerMoveC2SPacket.class)
public interface LbSpeedMovePacketAccessor {
    @Accessor("y")
    double amberware$speedGetY();

    @Mutable
    @Accessor("y")
    void amberware$speedSetY(double y);

    @Mutable
    @Accessor("onGround")
    void amberware$speedSetOnGround(boolean onGround);
}
