package amberware.modules.impl.movement.speed.modes;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerAfterJumpEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.module.setting.implement.SliderSettings;

public class SpeedSpeedYPort extends SpeedBHopBase {
    private final SliderSettings speed = setting(new SliderSettings(n("YPort Speed"), "Horizontal speed given on each jump.")
            .range(0.1f, 1f).setValue(0.4f));

    public SpeedSpeedYPort(ModeGroup group) {
        super(group, "YPort");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (!mc.player.isOnGround() && LbMove.moving()) {
            SpeedUtil.setVelocityY(-1.0);
        }
    }

    @EventHandler
    public void onAfterJump(LbPlayerAfterJumpEvent event) {
        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), speed.getValue()));
    }
}
