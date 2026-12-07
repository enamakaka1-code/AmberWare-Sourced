package amberware.lb.event;

import amberware.events.api.events.callables.EventCancellable;

public class LbPlayerJumpEvent extends EventCancellable {
    private float motion;
    private float yaw;

    public LbPlayerJumpEvent(float motion, float yaw) {
        this.motion = motion;
        this.yaw = yaw;
    }

    public float getMotion() {
        return motion;
    }

    public void setMotion(float motion) {
        this.motion = motion;
    }

    public float getYaw() {
        return yaw;
    }

    public void setYaw(float yaw) {
        this.yaw = yaw;
    }
}
