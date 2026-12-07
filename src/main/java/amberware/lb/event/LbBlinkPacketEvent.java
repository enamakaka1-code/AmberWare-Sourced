package amberware.lb.event;

import amberware.events.api.events.Event;
import amberware.lb.LbBlink;
import net.minecraft.network.packet.Packet;

public class LbBlinkPacketEvent implements Event {
    private final Packet<?> packet;
    private final boolean outgoing;

    public LbBlinkPacketEvent(Packet<?> packet, boolean outgoing) {
        this.packet = packet;
        this.outgoing = outgoing;
    }

    public Packet<?> getPacket() {
        return packet;
    }

    public boolean isOutgoing() {
        return outgoing;
    }

    public boolean getOutgoing() {
        return outgoing;
    }

    private LbBlink.Action action = LbBlink.Action.FLUSH;

    public LbBlink.Action getAction() {
        return action;
    }

    public void setAction(LbBlink.Action value) {
        if (value.ordinal() > action.ordinal()) action = value;
    }
}
