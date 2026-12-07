package amberware.modules.impl.movement.noslow;

import amberware.lb.LbModule;
import amberware.lb.ToggleGroup;
import amberware.modules.impl.movement.noslow.modes.shared.NoSlowSharedGrim2371;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.util.math.Vec2f;

public abstract class NoSlowUseActionHandler extends ToggleGroup {
    private final SliderSettings forwardMultiplier;
    private final SliderSettings sidewaysMultiplier;

    protected NoSlowUseActionHandler(LbModule module, String name, String description) {
        super(module, name, description, true);
        forwardMultiplier = setting(new SliderSettings(name + " Forward",
                "Forward speed while doing this (1 = no slowdown).").range(0f, 1f).setValue(1f));
        sidewaysMultiplier = setting(new SliderSettings(name + " Sideways",
                "Sideways speed while doing this (1 = no slowdown).").range(0f, 1f).setValue(1f));
    }

    public Vec2f getMultiplier(float forward, float sideways) {
        if (!enabled() || NoSlowSharedGrim2371.shouldPreventNoSlow()) {
            return new Vec2f(forward, sideways);
        }

        return new Vec2f(forwardMultiplier.getValue(), sidewaysMultiplier.getValue());
    }

    public boolean live() {
        return true;
    }

    public boolean runningNow() {
        return module.running() && enabled() && live();
    }

    @Override
    protected boolean selected() {
        return enabled() && mc.player != null && live();
    }

    @Override
    public boolean settingsVisible() {
        return enabled();
    }
}
