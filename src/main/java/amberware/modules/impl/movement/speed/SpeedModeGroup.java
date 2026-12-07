package amberware.modules.impl.movement.speed;

import amberware.lb.LbNode;
import amberware.lb.ModeGroup;

import java.util.function.BooleanSupplier;

public class SpeedModeGroup extends ModeGroup {
    public final String prefix;
    private final LbNode parentNode;
    private final BooleanSupplier active;

    public SpeedModeGroup(Speed module, LbNode parent, String prefix, String description, BooleanSupplier active) {
        super(module, parent, prefix + "Mode", description, "Safe");
        this.prefix = prefix;
        this.parentNode = parent;
        this.active = active;
    }

    @Override
    protected boolean selected() {
        return active.getAsBoolean();
    }

    @Override
    public boolean settingsVisible() {
        return parentNode == null || parentNode.settingsVisible();
    }
}
