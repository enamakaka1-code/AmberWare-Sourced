package amberware.modules.impl.movement.noslow;

import amberware.lb.Mode;
import amberware.lb.ModeGroup;

import java.util.function.BooleanSupplier;

public abstract class NoSlowMode extends Mode {
    private final BooleanSupplier gate;

    protected NoSlowMode(ModeGroup group, String name, BooleanSupplier gate) {
        super(group, name);
        this.gate = gate;
    }

    protected boolean live() {
        return mc.player != null && gate.getAsBoolean();
    }
}
