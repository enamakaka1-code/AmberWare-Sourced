package amberware.lb.event;

import amberware.events.api.events.Event;

public class LbPlayerUseMultiplierEvent implements Event {
    private float forward;
    private float sideways;

    public LbPlayerUseMultiplierEvent(float forward, float sideways) {
        this.forward = forward;
        this.sideways = sideways;
    }

    public float getForward() {
        return forward;
    }

    public void setForward(float forward) {
        this.forward = forward;
    }

    public float getSideways() {
        return sideways;
    }

    public void setSideways(float sideways) {
        this.sideways = sideways;
    }
}
