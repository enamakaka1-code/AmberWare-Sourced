package amberware.modules.impl.movement.step.event;

import amberware.events.api.events.Event;
import net.minecraft.util.math.Vec3d;

public class LbPlayerStepSuccessEvent implements Event {
    private final Vec3d movementVec;
    private Vec3d adjustedVec;

    public LbPlayerStepSuccessEvent(Vec3d movementVec, Vec3d adjustedVec) {
        this.movementVec = movementVec;
        this.adjustedVec = adjustedVec;
    }

    public Vec3d getMovementVec() {
        return movementVec;
    }

    public Vec3d getAdjustedVec() {
        return adjustedVec;
    }

    public void setAdjustedVec(Vec3d adjustedVec) {
        this.adjustedVec = adjustedVec;
    }
}
