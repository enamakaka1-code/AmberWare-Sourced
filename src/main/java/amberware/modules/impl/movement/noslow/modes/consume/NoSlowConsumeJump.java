package amberware.modules.impl.movement.noslow.modes.consume;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.noslow.NoSlowMode;

import java.util.function.BooleanSupplier;

public class NoSlowConsumeJump extends NoSlowMode {
    public NoSlowConsumeJump(ModeGroup group, BooleanSupplier gate) {
        super(group, "Jump", gate);
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (!live()) return;

        if (mc.player.isUsingItem() && LbMove.moving()) {
            event.setJump(true);
        }
    }
}
