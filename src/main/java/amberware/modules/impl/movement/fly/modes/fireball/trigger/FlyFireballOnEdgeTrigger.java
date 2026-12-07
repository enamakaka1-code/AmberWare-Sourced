package amberware.modules.impl.movement.fly.modes.fireball.trigger;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.impl.movement.fly.modes.fireball.FlyFireball;
import amberware.modules.module.setting.implement.SliderSettings;

public class FlyFireballOnEdgeTrigger extends Mode {
    private final FlyFireball fireball;

    private final SliderSettings edgeDistance = setting(new SliderSettings("Edge Distance",
            "How close to the edge you must be.").range(0.01f, 0.5f).setValue(0.01f));

    public FlyFireballOnEdgeTrigger(ModeGroup group, FlyFireball fireball) {
        super(group, "OnEdge");
        this.fireball = fireball;
    }

    @EventHandler(Priority.LOWEST)
    public void onMovementInput(LbMovementInputEvent event) {
        boolean shouldBeActive = mc.player.isOnGround() && !mc.player.isSneaking();

        if (shouldBeActive && FlyUtil.isCloseToEdge(event.getDirectionalInput(), edgeDistance.getValue())) {
            fireball.wasTriggered = true;
        }
    }
}
