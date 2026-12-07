package amberware.modules.impl.movement.noslow.modes.consume;

import amberware.events.api.EventHandler;
import amberware.lb.LbEventState;
import amberware.lb.LbMove;
import amberware.lb.LbNet;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbNetworkMovementTickEvent;
import amberware.modules.impl.movement.noslow.NoSlowMode;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.math.Direction;

import java.util.function.BooleanSupplier;

public class NoSlowConsumeRelease extends NoSlowMode {
    public NoSlowConsumeRelease(ModeGroup group, BooleanSupplier gate) {
        super(group, "Release", gate);
    }

    @EventHandler
    public void onNetworkTick(LbNetworkMovementTickEvent event) {
        if (!live()) return;

        if (mc.player.isUsingItem() && event.getState() == LbEventState.PRE && LbMove.moving()) {
            LbNet.send(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.RELEASE_USE_ITEM,
                    mc.player.getBlockPos(), Direction.UP));
        }
    }
}
