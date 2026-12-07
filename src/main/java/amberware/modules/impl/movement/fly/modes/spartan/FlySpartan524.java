package amberware.modules.impl.movement.fly.modes.spartan;

import amberware.events.api.EventHandler;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbPlayerMoveEvent;
import net.minecraft.util.math.Vec3d;

public class FlySpartan524 extends Mode {
    public FlySpartan524(ModeGroup group) {
        super(group, "Spartan524");
    }

    @EventHandler
    public void onPlayerMove(LbPlayerMoveEvent event) {
        double yaw = Math.toRadians(mc.player.getYaw());
        event.setMovement(new Vec3d(-Math.sin(yaw) * 0.28, 0.0, Math.cos(yaw) * 0.28));
    }
}
