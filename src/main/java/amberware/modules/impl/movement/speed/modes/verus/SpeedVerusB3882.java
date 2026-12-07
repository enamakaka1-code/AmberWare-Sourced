package amberware.modules.impl.movement.speed.modes.verus;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.LbPriority;
import amberware.lb.LbSequence;
import amberware.lb.LbTimer;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerAfterJumpEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedBHopBase;
import net.minecraft.entity.MovementType;

public class SpeedVerusB3882 extends SpeedBHopBase {
    public SpeedVerusB3882(ModeGroup group) {
        super(group, "VerusB3882");
    }

    @Override
    public void enable() {
        LbSequence.start(this, s -> {
            while (true) {
                LbTimer.request(2.0F, LbPriority.IMPORTANT_FOR_USAGE_1, module);
                s.waitTicks(101);
                s.waitTicks(1);
            }
        });
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onAfterJump(LbPlayerAfterJumpEvent event) {
        mc.player.setVelocity(SpeedUtil.multiplyXZ(mc.player.getVelocity(), 1.1F));
    }

    @EventHandler
    public void onMove(LbPlayerMoveEvent event) {
        if (event.getType() == MovementType.SELF && LbMove.moving()) {
            var movement = event.getMovement();
            event.setMovement(LbMove.withStrafe(movement, movement.horizontalLength(), 1.0));
        }
    }
}
