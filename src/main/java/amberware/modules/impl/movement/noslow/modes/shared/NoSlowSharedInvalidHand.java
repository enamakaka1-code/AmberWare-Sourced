package amberware.modules.impl.movement.noslow.modes.shared;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbNet;
import amberware.lb.ModeGroup;
import amberware.modules.impl.movement.noslow.NoSlowMode;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;

import java.util.function.BooleanSupplier;

public class NoSlowSharedInvalidHand extends NoSlowMode {
    public NoSlowSharedInvalidHand(ModeGroup group, BooleanSupplier gate) {
        super(group, "InvalidHand", gate);
    }

    @EventHandler(Priority.LOWEST)
    public void onPacket(PacketEvent event) {
        if (event.isCancelled() || !event.isSend() || !live()) return;

        if (event.getPacket() instanceof PlayerInteractItemC2SPacket packet) {
            event.cancel();
            LbNet.sendSilently(new PlayerInteractItemC2SPacket(null, packet.getSequence(), packet.getYaw(), packet.getPitch()));
        }
    }
}
