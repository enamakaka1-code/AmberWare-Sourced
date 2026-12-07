package amberware.modules.impl.movement.fly.modes.grim;

import amberware.events.api.EventHandler;
import amberware.lb.LbBlink;
import amberware.lb.LbEventState;
import amberware.lb.LbMove;
import amberware.lb.LbNet;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.lb.event.LbNetworkMovementTickEvent;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.s2c.common.CommonPingS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;

public class FlyGrim2373Jan15 extends Mode {
    private final BooleanSetting autoLag = setting(new BooleanSetting("Auto Lag In Air",
            "Starts on its own after some ticks in the air.").setValue(true));
    private final SliderSettings airTick = setting(new SliderSettings("Air Tick",
            "Ticks in the air before it starts.").range(0, 12).setValue(3));

    private boolean isStarted = false;
    private volatile boolean shouldDelay = false;

    public FlyGrim2373Jan15(ModeGroup group) {
        super(group, "Grim2373Jan15");
    }

    @Override
    public void disable() {
        isStarted = false;
        shouldDelay = false;
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        Packet<?> packet = event.getPacket();
        if (mc.player != null && packet instanceof EntityVelocityUpdateS2CPacket velocity && velocity.getEntityId() == mc.player.getId()) {
            shouldDelay = true;
        }

        if (shouldDelay) {
            if (packet instanceof CommonPingS2CPacket) {
                event.setAction(LbBlink.Action.QUEUE);
            } else if (packet instanceof PlayerPositionLookS2CPacket) {
                event.setAction(LbBlink.Action.FLUSH);
            } else {
                event.setAction(LbBlink.Action.PASS);
            }
        }
    }

    @EventHandler
    public void onNetworkMovementTick(LbNetworkMovementTickEvent event) {
        if (event.getState() == LbEventState.POST) {
            if (isStarted) {
                sendFallFlying();
            }
            return;
        }

        if (isStarted) {
            return;
        }

        if (autoLag.isValue() && LbMove.airTicks() >= airTick.getInt() || shouldDelay) {
            isStarted = true;
            sendFallFlying();
        }
    }

    private void sendFallFlying() {
        LbNet.send(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
    }
}
