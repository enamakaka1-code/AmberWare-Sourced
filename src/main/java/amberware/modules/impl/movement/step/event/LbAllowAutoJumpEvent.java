package amberware.modules.impl.movement.step.event;

import amberware.events.api.events.Event;

public class LbAllowAutoJumpEvent implements Event {
    private boolean allowed;

    public LbAllowAutoJumpEvent(boolean allowed) {
        this.allowed = allowed;
    }

    public boolean isAllowed() {
        return allowed;
    }

    public void setAllowed(boolean allowed) {
        this.allowed = allowed;
    }
}
