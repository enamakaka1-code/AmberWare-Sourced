package amberware.modules.impl.movement.noweb.modes;

import amberware.lb.LbModule;
import amberware.lb.LbMove;
import amberware.lb.LbNode;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.modules.impl.movement.noweb.NoWebMode;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public class NoWebStrafe extends NoWebMode {
    private final SliderSettings strength = setting(new SliderSettings("Strength", "Speed you strafe at inside webs.")
            .range(0.01f, 0.8f).setValue(0.23f));
    private final Motion motionY;
    private final BooleanSetting onlyGround;

    public NoWebStrafe(ModeGroup group) {
        super(group, "Strafe");
        motionY = new Motion(module, this);
        onlyGround = setting(new BooleanSetting("Only On Ground", "Only strafes while on the ground.").setValue(false));
    }

    private static final class Motion extends ToggleGroup {
        final SliderSettings motionStrength = setting(new SliderSettings("Motion Y Strength", "Vertical speed inside webs.")
                .range(-2.0f, 2.0f).setValue(0.6f));

        Motion(LbModule module, LbNode parent) {
            super(module, parent, "Motion Y", "Also sets your vertical speed inside webs.", false);
        }
    }

    @Override
    public boolean handleEntityCollision(BlockPos pos) {
        ClientPlayerEntity player = mc.player;
        if (LbMove.moving()) {
            if (player.isOnGround() || !onlyGround.isValue()) {
                player.setVelocity(LbMove.withStrafe(player.getVelocity(), strength.getValue()));
            }

            if (motionY.enabled()) {
                Vec3d v = player.getVelocity();
                player.setVelocity(v.x, motionY.motionStrength.getValue(), v.z);
            }
        }
        return false;
    }
}
