package amberware.modules.impl.movement.noslow.modes.blocking;

import amberware.events.api.EventHandler;
import amberware.lb.LbBlink;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.modules.impl.movement.noslow.NoSlowMode;
import amberware.modules.impl.movement.noslow.NoSlowUtil;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

import java.util.function.BooleanSupplier;

public class NoSlowBlockingBlink extends NoSlowMode {
    public NoSlowBlockingBlink(ModeGroup group, BooleanSupplier gate) {
        super(group, "Blink", gate);
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        if (!event.isOutgoing() || !live() || !NoSlowUtil.isBlockAction(mc.player)) {
            return;
        }

        if (event.getPacket() instanceof PlayerMoveC2SPacket) {
            event.setAction(LbBlink.Action.QUEUE);
        } else if (event.getAction() == LbBlink.Action.FLUSH) {
            event.setAction(LbBlink.Action.PASS);
        }
    }
}
