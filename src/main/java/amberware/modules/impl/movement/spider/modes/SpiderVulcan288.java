package amberware.modules.impl.movement.spider.modes;

import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class SpiderVulcan288 extends Mode {
    private boolean requiresStop = false;

    public SpiderVulcan288(ModeGroup group) {
        super(group, "Vulcan288");
    }

    @Override
    public void enable() {
        LbSequence.start(this, s -> {
            while (true) {
                ClientPlayerEntity player = mc.player;
                if (player != null) {
                    if (player.horizontalCollision) {
                        if (!player.isClimbing()) {
                            requiresStop = true;
                            s.waitTicks(2);
                            setVelocityY(9.6599696);
                            s.waitTicks(2);
                            if (mc.player != null) mc.player.setVelocity(0.0, 0.0001, 0.0);
                        }
                    } else if (requiresStop) {
                        setVelocityY(0.0);
                        requiresStop = false;
                    }
                }
                s.waitTicks(1);
            }
        });
    }

    private void setVelocityY(double y) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return;
        Vec3d v = player.getVelocity();
        player.setVelocity(v.x, y, v.z);
    }
}
