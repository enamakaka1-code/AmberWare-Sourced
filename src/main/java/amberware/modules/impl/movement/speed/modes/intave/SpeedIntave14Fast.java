package amberware.modules.impl.movement.speed.modes.intave;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.LbPriority;
import amberware.lb.LbTimer;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedBHopBase;
import amberware.modules.module.setting.implement.BooleanSetting;

public class SpeedIntave14Fast extends SpeedBHopBase {
    private final BooleanSetting timer = setting(new BooleanSetting(n("Intave Timer"), "Runs the game very slightly faster.")
            .setValue(true));

    public SpeedIntave14Fast(ModeGroup group) {
        super(group, "Intave14Fast");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        var player = mc.player;
        switch (LbMove.airTicks()) {
            case 1 -> player.setVelocity(SpeedUtil.multiplyXZ(player.getVelocity(), 1.04F));
            case 2, 3, 4 -> player.setVelocity(SpeedUtil.multiplyXZ(player.getVelocity(), 1.02F));
            default -> {
            }
        }

        if (timer.isValue()) {
            LbTimer.request(1.002f, LbPriority.NOT_IMPORTANT, module);
        }
    }
}
