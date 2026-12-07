package amberware.lb.event;

import amberware.events.api.events.Event;
import amberware.lb.DirectionalInput;

public class LbMovementInputEvent implements Event {
    private DirectionalInput directionalInput;
    private boolean jump;
    private boolean sneak;

    public LbMovementInputEvent(DirectionalInput directionalInput, boolean jump, boolean sneak) {
        this.directionalInput = directionalInput;
        this.jump = jump;
        this.sneak = sneak;
    }

    public DirectionalInput getDirectionalInput() {
        return directionalInput;
    }

    public void setDirectionalInput(DirectionalInput directionalInput) {
        this.directionalInput = directionalInput;
    }

    public boolean isJump() {
        return jump;
    }

    public boolean getJump() {
        return jump;
    }

    public void setJump(boolean jump) {
        this.jump = jump;
    }

    public boolean isSneak() {
        return sneak;
    }

    public boolean getSneak() {
        return sneak;
    }

    public void setSneak(boolean sneak) {
        this.sneak = sneak;
    }
}
