package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbModules;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;

public class VelocityHypixel extends VelocityMode {
    private volatile boolean absorbedVelocity;

    public VelocityHypixel(ModeGroup group) {
        super(group, "Hypixel");
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;
        if (player == null) return;

        if (LbModules.isOn("Fly")) {
            return;
        }

        if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket packet && packet.getEntityId() == player.getId()) {
            if (!player.isOnGround()) {
                if (!absorbedVelocity) {
                    event.cancel();
                    absorbedVelocity = true;
                    return;
                }
            }
            VelocityUtil.setPacketVelocity(packet, player.getVelocity().x, packet.getVelocity().y, player.getVelocity().z);
        }
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (paused()) return;
        if (mc.player.isOnGround()) {
            absorbedVelocity = false;
        }
    }

    @Override
    public void disable() {
        absorbedVelocity = false;
    }
}
