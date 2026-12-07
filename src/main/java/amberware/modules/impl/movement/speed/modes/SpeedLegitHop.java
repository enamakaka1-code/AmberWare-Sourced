package amberware.modules.impl.movement.speed.modes;

import amberware.events.api.EventHandler;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbMovementInputEvent;

public class SpeedLegitHop extends SpeedBHopBase {
    public SpeedLegitHop(ModeGroup group) {
        super(group, "LegitHop");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }
}
