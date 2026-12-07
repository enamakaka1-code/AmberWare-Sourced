package amberware.modules.impl.movement.speed.modes.matrix;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedBHopBase;

public class SpeedMatrix7 extends SpeedBHopBase {
    public SpeedMatrix7(ModeGroup group) {
        super(group, "Matrix7");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        var player = mc.player;
        if (!LbMove.moving()) return;
        if (player.isOnGround()) {
            SpeedUtil.setVelocityY(0.419652);
            player.setVelocity(LbMove.withStrafe(player.getVelocity()));
        } else {
            var v = player.getVelocity();
            if (v.x * v.x + v.z * v.z < 0.04) {
                player.setVelocity(LbMove.withStrafe(v));
            }
        }
    }
}
