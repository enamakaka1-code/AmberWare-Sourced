package amberware.modules.impl.movement.fly.modes.grim;

import amberware.events.api.EventHandler;
import amberware.lb.LbEventState;
import amberware.lb.LbPriority;
import amberware.lb.LbTimer;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbNetworkMovementTickEvent;
import amberware.lb.event.LbPlayerTickEvent;
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.module.setting.implement.SliderSettings;

public class FlyGrim2859V extends Mode {
    private final SliderSettings toggle = setting(new SliderSettings("Grim Toggle",
            "Turns Fly off after this many ticks (0 = never).").range(0, 100).setValue(0));
    private final SliderSettings timer = setting(new SliderSettings("Grim Timer",
            "Game speed for the first ticks of the jump.").range(0.1f, 1f).setValue(0.446f));

    private int ticks = 0;

    public FlyGrim2859V(ModeGroup group) {
        super(group, "Grim2859-V");
    }

    @Override
    public void enable() {
        ticks = 0;
    }

    @EventHandler
    public void onPlayerTick(LbPlayerTickEvent event) {
        int toggleTicks = toggle.getInt();
        if (ticks == 0) {
            mc.player.jump();
        } else if (ticks <= 5) {
            LbTimer.request(timer.getValue(), LbPriority.IMPORTANT_FOR_USAGE_2, module, 1);
        } else if (ticks >= toggleTicks && toggleTicks != 0) {
            ((Fly) module).disableFly();
        }

        ticks++;
    }

    @EventHandler
    public void onNetworkMovementTick(LbNetworkMovementTickEvent event) {
        if (ticks >= 2 && event.getState() == LbEventState.PRE) {
            event.setX(event.getX() + 1152);
            event.setZ(event.getZ() + 1152);
        }
    }
}
