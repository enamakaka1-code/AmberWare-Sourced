package amberware.modules.impl.combat.velocity.modes;

import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.modules.impl.combat.velocity.Velocity;

public abstract class VelocityMode extends Mode {
    protected VelocityMode(ModeGroup group, String name) {
        super(group, name);
    }

    protected Velocity velocity() {
        return (Velocity) module;
    }

    protected boolean paused() {
        return velocity().pause > 0;
    }

    protected void later(int ticks, Runnable action) {
        if (ticks <= 0) {
            action.run();
            return;
        }
        if (mc.isOnThread()) {
            LbSequence.start(this, s -> {
                s.waitTicks(ticks);
                action.run();
            });
        } else {
            mc.execute(() -> {
                if (isActive()) later(ticks, action);
            });
        }
    }
}
