package amberware.modules.impl.movement.fly.modes.fireball.trigger;

import amberware.events.api.EventHandler;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.fly.modes.fireball.FlyFireball;

public class FlyFireballInstantTrigger extends Mode {
    private final FlyFireball fireball;

    public FlyFireballInstantTrigger(ModeGroup group, FlyFireball fireball) {
        super(group, "Instant");
        this.fireball = fireball;
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        fireball.wasTriggered = true;
    }
}
