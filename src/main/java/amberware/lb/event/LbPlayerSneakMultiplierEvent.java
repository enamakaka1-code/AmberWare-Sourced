package amberware.lb.event;

import amberware.events.api.events.Event;

public class LbPlayerSneakMultiplierEvent implements Event {
    private double multiplier;

    public LbPlayerSneakMultiplierEvent(double multiplier) {
        this.multiplier = multiplier;
    }

    public double getMultiplier() {
        return multiplier;
    }

    public void setMultiplier(double multiplier) {
        this.multiplier = multiplier;
    }
}
