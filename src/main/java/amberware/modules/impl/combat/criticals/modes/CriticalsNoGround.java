package amberware.modules.impl.combat.criticals.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.mixin.lb.criticals.LbCritMovePacketAccessor;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

public class CriticalsNoGround extends Mode {
    public CriticalsNoGround(ModeGroup group) {
        super(group, "NoGround");
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.isSend() && event.getPacket() instanceof PlayerMoveC2SPacket packet) {
            ((LbCritMovePacketAccessor) packet).amberware$critSetOnGround(false);
        }
    }
}
