package amberware.modules.impl.movement.speed.modes.vulcan;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.LbSequence;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerAfterJumpEvent;
import amberware.mixin.lb.speed.LbSpeedMovePacketAccessor;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedBHopBase;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

public class SpeedVulcan288 extends SpeedBHopBase {
    public SpeedVulcan288(ModeGroup group) {
        super(group, "Vulcan288");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onAfterJump(LbPlayerAfterJumpEvent event) {
        LbSequence.start(this, s -> {
            boolean hasSpeed = SpeedUtil.speedAmplifier() != 0;

            strafe(hasSpeed ? 0.771 : 0.5);
            s.waitTicks(1);
            strafe(hasSpeed ? 0.605 : 0.31);
            s.waitTicks(1);
            strafe(hasSpeed ? 0.57 : 0.29);
            SpeedUtil.setVelocityY(hasSpeed ? -0.5 : -0.37);
            s.waitTicks(1);
            strafe(hasSpeed ? 0.595 : 0.27);
            s.waitTicks(1);
            strafe(hasSpeed ? 0.595 : 0.28);
        });
    }

    private void strafe(double speed) {
        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), speed));
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        boolean hasSpeed = SpeedUtil.speedAmplifier() != 0;
        if (!mc.player.isOnGround() && Math.abs(mc.player.fallDistance) > 0 && hasSpeed) {
            mc.player.setVelocity(SpeedUtil.multiplyXZ(mc.player.getVelocity(), 1.055));
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.getPacket() instanceof PlayerMoveC2SPacket packet && mc.player != null && mc.player.getVelocity().y < 0) {
            ((LbSpeedMovePacketAccessor) packet).amberware$speedSetOnGround(true);
        }
    }
}
