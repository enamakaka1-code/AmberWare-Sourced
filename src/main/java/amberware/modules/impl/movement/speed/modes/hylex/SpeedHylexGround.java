package amberware.modules.impl.movement.speed.modes.hylex;

import amberware.events.api.EventHandler;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedMode;

public class SpeedHylexGround extends SpeedMode {
    private int groundTicks = 0;

    public SpeedHylexGround(ModeGroup group) {
        super(group, "HylexGround");
    }

    @Override
    public void enable() {
        groundTicks = 0;
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        var player = mc.player;
        if (!player.isOnGround()) {
            groundTicks = 0;
            return;
        }

        groundTicks++;
        if (groundTicks <= 5) return;
        if (player.hurtTime >= 1) return;
        if (SpeedUtil.speedAmplifier() >= 1) return;

        if (!(mc.options.leftKey.isPressed() || mc.options.rightKey.isPressed())) {
            player.setVelocity(player.getVelocity().multiply(1.2174, 1.0, 1.2174));
            return;
        }

        player.setVelocity(player.getVelocity().multiply(1.214, 1.0, 1.214));
    }
}
