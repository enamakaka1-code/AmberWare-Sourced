package amberware.lb.event;

import amberware.events.api.events.Event;
import net.minecraft.entity.MovementType;
import net.minecraft.util.math.Vec3d;

public class LbPlayerMoveEvent implements Event {
    private final MovementType type;
    private Vec3d movement;

    public LbPlayerMoveEvent(MovementType type, Vec3d movement) {
        this.type = type;
        this.movement = movement;
    }

    public MovementType getType() {
        return type;
    }

    public Vec3d getMovement() {
        return movement;
    }

    public void setMovement(Vec3d movement) {
        this.movement = movement;
    }
}
