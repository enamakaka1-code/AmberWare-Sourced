package amberware.modules.impl.movement.safewalk.event;

import amberware.events.api.events.Event;

public class LbPlayerSafeWalkEvent implements Event {
    private boolean safeWalk;

    public LbPlayerSafeWalkEvent() {
        this(false);
    }

    public LbPlayerSafeWalkEvent(boolean safeWalk) {
        this.safeWalk = safeWalk;
    }

    public boolean isSafeWalk() {
        return safeWalk;
    }

    public void setSafeWalk(boolean safeWalk) {
        this.safeWalk = safeWalk;
    }
}
