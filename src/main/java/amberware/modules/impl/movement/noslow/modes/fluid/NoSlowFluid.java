package amberware.modules.impl.movement.noslow.modes.fluid;

import amberware.events.api.EventHandler;
import amberware.lb.LbModule;
import amberware.lb.ToggleGroup;
import amberware.modules.impl.movement.noslow.event.FluidPushEvent;
import amberware.modules.impl.movement.noslow.event.PlayerFluidCollisionCheckEvent;
import amberware.modules.module.setting.implement.BooleanSetting;

public class NoSlowFluid extends ToggleGroup {
    private final BooleanSetting collision = setting(new BooleanSetting("Collision",
            "Keep touching fluids normally. Off: you are never counted as under a fluid and currents never push you.")
            .setValue(true));

    public NoSlowFluid(LbModule module) {
        super(module, "Fluid", "Stops water and lava currents from pushing you.", true);
    }

    @EventHandler
    public void onFluidPush(FluidPushEvent event) {
        event.cancel();
    }

    @EventHandler
    public void onFluidCollisionCheck(PlayerFluidCollisionCheckEvent event) {
        if (!collision.isValue()) {
            event.cancel();
        }
    }
}
