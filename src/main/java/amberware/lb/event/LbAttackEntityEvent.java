package amberware.lb.event;

import amberware.events.api.events.callables.EventCancellable;
import net.minecraft.entity.Entity;

public class LbAttackEntityEvent extends EventCancellable {
    private final Entity entity;

    public LbAttackEntityEvent(Entity entity) {
        this.entity = entity;
    }

    public Entity getEntity() {
        return entity;
    }
}
