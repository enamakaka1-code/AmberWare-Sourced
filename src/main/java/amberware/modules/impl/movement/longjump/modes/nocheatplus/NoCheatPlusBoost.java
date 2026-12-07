package amberware.modules.impl.movement.longjump.modes.nocheatplus;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.movement.longjump.LongJump;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.util.math.Vec3d;

public class NoCheatPlusBoost extends Mode {
    private final LongJump longJump;

    public final SliderSettings ncpBoost = setting(new SliderSettings("NCP Boost", "How much your jump speed is multiplied.")
            .range(1f, 10f).setValue(4.25f));

    public NoCheatPlusBoost(LongJump longJump, ModeGroup group) {
        super(group, "NoCheatPlusBoost");
        this.longJump = longJump;
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (longJump.canBoost) {
            Vec3d v = mc.player.getVelocity();
            mc.player.setVelocity(v.x * ncpBoost.getValue(), v.y, v.z * ncpBoost.getValue());
            longJump.boosted = true;
        }
        longJump.canBoost = false;
    }

    @EventHandler
    public void onMove(LbPlayerMoveEvent event) {
        if (!LbMove.moving() && longJump.jumped) {
            LbMove.stopXZVelocity();
        }
    }
}
