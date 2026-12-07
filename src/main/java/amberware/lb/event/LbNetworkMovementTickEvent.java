package amberware.lb.event;

import amberware.events.api.events.callables.EventCancellable;
import amberware.lb.LbEventState;

public class LbNetworkMovementTickEvent extends EventCancellable {
    private final LbEventState state;
    private double x;
    private double y;
    private double z;
    private boolean ground;

    public LbNetworkMovementTickEvent(LbEventState state, double x, double y, double z, boolean ground) {
        this.state = state;
        this.x = x;
        this.y = y;
        this.z = z;
        this.ground = ground;
    }

    public LbEventState getState() {
        return state;
    }

    public double getX() {
        return x;
    }

    public void setX(double x) {
        this.x = x;
    }

    public double getY() {
        return y;
    }

    public void setY(double y) {
        this.y = y;
    }

    public double getZ() {
        return z;
    }

    public void setZ(double z) {
        this.z = z;
    }

    public boolean isGround() {
        return ground;
    }

    public boolean getGround() {
        return ground;
    }

    public void setGround(boolean ground) {
        this.ground = ground;
    }
}
