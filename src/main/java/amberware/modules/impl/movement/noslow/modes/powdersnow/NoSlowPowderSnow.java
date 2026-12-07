package amberware.modules.impl.movement.noslow.modes.powdersnow;

import amberware.lb.LbModule;
import amberware.lb.ToggleGroup;
import amberware.modules.module.setting.implement.SliderSettings;

public class NoSlowPowderSnow extends ToggleGroup {
    public final SliderSettings multiplier = setting(new SliderSettings("Powder Snow Multiplier",
            "Speed kept each tick inside powder snow (1 = no slowdown).").range(0.4f, 2f).setValue(1f));

    public NoSlowPowderSnow(LbModule module) {
        super(module, "Powder Snow", "No slowdown inside powder snow.", true);
    }

    public boolean runningNow() {
        return module.running() && enabled();
    }
}
