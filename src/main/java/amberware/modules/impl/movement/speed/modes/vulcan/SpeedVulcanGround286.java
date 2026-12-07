package amberware.modules.impl.movement.speed.modes.vulcan;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.mixin.lb.speed.LbSpeedMovePacketAccessor;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedBHopBase;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

public class SpeedVulcanGround286 extends SpeedBHopBase {
    public SpeedVulcanGround286(ModeGroup group) {
        super(group, "VulcanGround286");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        var player = mc.player;
        if (LbMove.moving() && collidesBottomVertical() && !mc.options.jumpKey.isPressed()) {
            StatusEffectInstance speedEffect = player.getStatusEffect(StatusEffects.SPEED);
            boolean isAffectedBySpeed = speedEffect != null && speedEffect.getAmplifier() > 0;
            boolean isMovingSideways = LbMove.movementSideways() != 0f;

            double strafe = isAffectedBySpeed ? 0.59 : isMovingSideways ? 0.41 : 0.42;

            player.setVelocity(LbMove.withStrafe(player.getVelocity(), strafe));
            SpeedUtil.setVelocityY(0.005);
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.getPacket() instanceof PlayerMoveC2SPacket packet && mc.player != null && packet.changesPosition()
                && collidesBottomVertical() && !mc.options.jumpKey.isPressed()) {
            LbSpeedMovePacketAccessor accessor = (LbSpeedMovePacketAccessor) packet;
            accessor.amberware$speedSetY(accessor.amberware$speedGetY() + 0.005);
        }
    }

    private boolean collidesBottomVertical() {
        return SpeedUtil.anyBlockCollision(mc.player.getBoundingBox().offset(0.0, -0.005, 0.0));
    }

    @EventHandler
    public void onJump(LbPlayerJumpEvent event) {
        if (!mc.options.jumpKey.isPressed()) event.cancel();
    }
}
