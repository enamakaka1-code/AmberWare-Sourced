package amberware.modules.impl.movement.fly.modes.polar;

import amberware.events.api.EventHandler;
import amberware.lb.LbBlink;
import amberware.lb.LbNet;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.fly.Fly;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.common.CommonPingS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;

public class FlyHycraftDamage extends Mode {
    private volatile boolean damageTaken = false;
    private volatile boolean release = false;
    private volatile int ticks = 0;

    public FlyHycraftDamage(ModeGroup group) {
        super(group, "HycraftDamage");
    }

    @Override
    public void enable() {
        ticks = 0;
        damageTaken = false;
        release = false;
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (ticks > 0) {
            ticks--;
        }
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        if (event.isOutgoing() || mc.player == null) {
            return;
        }
        Packet<?> packet = event.getPacket();

        if (packet instanceof EntityDamageS2CPacket damage && damage.entityId() == mc.player.getId() && ticks <= 0) {
            damageTaken = true;
            ticks = 40;
            LbNet.handlePacket(packet);
            event.setAction(LbBlink.Action.QUEUE);
        } else if (packet instanceof EntityVelocityUpdateS2CPacket velocity && velocity.getEntityId() == mc.player.getId() && damageTaken) {
            damageTaken = false;
            release = true;
            LbNet.handlePacket(packet);
            event.setAction(LbBlink.Action.QUEUE);
        } else if (packet instanceof CommonPingS2CPacket) {
            if (ticks <= 0) {
                if (release) {
                    ((Fly) module).disableFly();
                }
                return;
            }

            ticks--;
            event.setAction(LbBlink.Action.QUEUE);
        } else {
            event.setAction(LbBlink.Action.PASS);
        }
    }
}
