package amberware.modules.impl.movement.noweb.modes;

import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.modules.impl.movement.noweb.NoWebMode;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;

public class NoWebIntave14 extends NoWebMode {
    public NoWebIntave14(ModeGroup group) {
        super(group, "Intave14");
    }

    @Override
    public boolean handleEntityCollision(BlockPos pos) {
        ClientPlayerEntity player = mc.player;
        if (LbMove.moving()) {
            if (player.isOnGround()) {
                if (player.age % 3 == 0) {
                    player.setVelocity(LbMove.withStrafe(player.getVelocity(), player.getVelocity().horizontalLength(), 0.734));
                } else {
                    player.jump();
                    player.setVelocity(LbMove.withStrafe(player.getVelocity(), player.getVelocity().horizontalLength(), 0.346));
                }
            }
        }
        return false;
    }
}
