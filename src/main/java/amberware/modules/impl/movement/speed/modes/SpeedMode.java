package amberware.modules.impl.movement.speed.modes;

import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.modules.impl.movement.speed.Speed;
import amberware.modules.impl.movement.speed.SpeedModeGroup;

public abstract class SpeedMode extends Mode {
    protected SpeedMode(ModeGroup group, String name) {
        super(group, name);
    }

    public String n(String name) {
        return group instanceof SpeedModeGroup speedGroup ? speedGroup.prefix + name : name;
    }

    public Speed speed() {
        return (Speed) module;
    }

    protected boolean turnedOff() {
        return !module.isState() || group.getActiveMode() != this;
    }
}
