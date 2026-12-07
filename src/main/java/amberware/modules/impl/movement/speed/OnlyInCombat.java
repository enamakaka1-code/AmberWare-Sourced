package amberware.modules.impl.movement.speed;

import amberware.lb.ToggleGroup;

public final class OnlyInCombat extends ToggleGroup {
    public final SpeedModeGroup modes;

    OnlyInCombat(Speed speed) {
        super(speed, "Only In Combat", "Uses a separate speed mode while you are fighting.", false);
        modes = new SpeedModeGroup(speed, this, "Combat ", "Speed mode used while in combat.", () -> true);
        Speed.initializeSpeeds(modes);
    }

    @Override
    protected boolean selected() {
        return enabled() && ((Speed) module).isInCombat();
    }

    @Override
    public boolean settingsVisible() {
        return enabled();
    }
}
