package amberware.modules.impl.movement.fly.modes;

import amberware.events.api.EventHandler;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import net.minecraft.util.math.Vec3d;

public class FlyJetpack extends Mode {
    public FlyJetpack(ModeGroup group) {
        super(group, "Jetpack");
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (mc.player.input.playerInput.jump()) {
            Vec3d velocity = mc.player.getVelocity();
            mc.player.setVelocity(velocity.x * 1.1, velocity.y + 0.15, velocity.z * 1.1);
        }
    }
}
