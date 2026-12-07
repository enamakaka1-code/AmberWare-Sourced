package amberware.modules.impl.movement.noslow.event;

import amberware.events.api.events.callables.EventCancellable;
import net.minecraft.fluid.Fluid;
import net.minecraft.registry.tag.TagKey;

public class PlayerFluidCollisionCheckEvent extends EventCancellable {
    private final TagKey<Fluid> fluid;

    public PlayerFluidCollisionCheckEvent(TagKey<Fluid> fluid) {
        this.fluid = fluid;
    }

    public TagKey<Fluid> getFluid() {
        return fluid;
    }
}
