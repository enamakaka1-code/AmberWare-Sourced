package amberware.modules.impl.movement.speed.modes.vulcan;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.LbSequence;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerAfterJumpEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedBHopBase;

public class SpeedVulcan286 extends SpeedBHopBase {
    public SpeedVulcan286(ModeGroup group) {
        super(group, "Vulcan286");
    }

    private boolean goingSideways() {
        return LbMove.movementSideways() != 0f;
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onAfterJump(LbPlayerAfterJumpEvent event) {
        LbSequence.start(this, s -> {
            int speedLevel = SpeedUtil.speedAmplifier();

            s.waitTicks(1);
            mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(),
                    goingSideways() ? 0.3345 : 0.3355 * (1 + speedLevel * 0.3819)));

            s.waitTicks(1);
            if (mc.player.isSprinting()) {
                mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(),
                        goingSideways() ? 0.3235 : 0.3284 * (1 + speedLevel * 0.355)));
            }

            s.waitTicks(2);
            SpeedUtil.setVelocityY(-0.376);

            s.waitTicks(2);
            if (mc.player.speed > 0.298) {
                mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), 0.298));
            }
        });
    }
}
