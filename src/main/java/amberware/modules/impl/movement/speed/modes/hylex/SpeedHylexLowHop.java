package amberware.modules.impl.movement.speed.modes.hylex;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.modules.impl.movement.speed.modes.SpeedBHopBase;

public class SpeedHylexLowHop extends SpeedBHopBase {
    private int airTicks = 0;

    public SpeedHylexLowHop(ModeGroup group) {
        super(group, "HylexLowHop");
    }

    @Override
    public void enable() {
        airTicks = 0;
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        var player = mc.player;
        if (player.isOnGround()) {
            airTicks = 0;
            if (LbMove.moving() && LbMove.horizontalSpeed() < 0.32) {
                player.setVelocity(player.getVelocity().multiply(1.1, 1.0, 1.1));
            }
            return;
        }
        airTicks++;

        if (airTicks == 9 && LbMove.horizontalSpeed() < 0.29) {
            player.setVelocity(player.getVelocity().multiply(1.007, 1.0, 1.007));
        }

        if (airTicks == 1 && LbMove.horizontalSpeed() < 0.20) {
            player.setVelocity(player.getVelocity().multiply(1.01, 1.0, 1.01));
        }

        if (player.getVelocity().y > 0 && airTicks <= 2 && LbMove.horizontalSpeed() < 0.2) {
            player.setVelocity(player.getVelocity().multiply(1.02, 1.0, 1.02));
        }
    }

    @EventHandler
    public void onJump(LbPlayerJumpEvent event) {
        event.setMotion(0.33f);
    }
}
