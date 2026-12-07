package amberware.modules.impl.movement.spider.modes;

import amberware.events.api.EventHandler;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.util.math.Vec3d;

public class SpiderVanilla extends Mode {
    private final SliderSettings motion = setting(new SliderSettings("Motion", "How fast you climb up walls.")
            .range(0.05f, 0.8f).setValue(0.3f));

    public SpiderVanilla(ModeGroup group) {
        super(group, "Vanilla");
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (mc.player.horizontalCollision) {
            Vec3d v = mc.player.getVelocity();
            mc.player.setVelocity(v.x, motion.getValue(), v.z);
        }
    }
}
