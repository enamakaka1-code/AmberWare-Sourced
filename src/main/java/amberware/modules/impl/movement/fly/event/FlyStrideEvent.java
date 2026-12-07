package amberware.modules.impl.movement.fly.event;

import amberware.events.api.events.Event;

public class FlyStrideEvent implements Event {
    private float strideForce;

    public FlyStrideEvent(float strideForce) {
        this.strideForce = strideForce;
    }

    public float getStrideForce() {
        return strideForce;
    }

    public void setStrideForce(float strideForce) {
        this.strideForce = strideForce;
    }
}
