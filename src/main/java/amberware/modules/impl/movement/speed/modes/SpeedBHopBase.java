package amberware.modules.impl.movement.speed.modes;

import amberware.lb.ModeGroup;
import amberware.lb.event.LbMovementInputEvent;

public abstract class SpeedBHopBase extends SpeedMode {
    protected SpeedBHopBase(ModeGroup group, String name) {
        super(group, name);
    }

    protected void bhopInput(LbMovementInputEvent event) {
        if (!mc.player.isOnGround() || !event.getDirectionalInput().isMoving()) return;
        if (speed().doOptimizationsPreventJump()) return;
        event.setJump(true);
    }
}
