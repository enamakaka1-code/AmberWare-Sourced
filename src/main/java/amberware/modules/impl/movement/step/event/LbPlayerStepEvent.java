package amberware.modules.impl.movement.step.event;

import amberware.events.api.events.Event;

public class LbPlayerStepEvent implements Event {
    private float height;

    public LbPlayerStepEvent(float height) {
        this.height = height;
    }

    public float getHeight() {
        return height;
    }

    public void setHeight(float height) {
        this.height = height;
    }
}
