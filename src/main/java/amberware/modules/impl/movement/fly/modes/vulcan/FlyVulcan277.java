package amberware.modules.impl.movement.fly.modes.vulcan;

import amberware.events.api.EventHandler;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.fly.FlyUtil;

public class FlyVulcan277 extends Mode {
    public FlyVulcan277(ModeGroup group) {
        super(group, "Vulcan277");
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (mc.player.fallDistance > 0.1) {
            if (mc.player.age % 2 == 0) {
                FlyUtil.setVelocityY(-0.155);
            } else {
                FlyUtil.setVelocityY(-0.1);
            }
        }
    }
}
