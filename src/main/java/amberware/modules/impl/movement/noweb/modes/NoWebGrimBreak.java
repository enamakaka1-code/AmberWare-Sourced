package amberware.modules.impl.movement.noweb.modes;

import amberware.lb.LbNet;
import amberware.lb.ModeGroup;
import amberware.modules.impl.movement.noweb.NoWebMode;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.block.Blocks;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class NoWebGrimBreak extends NoWebMode {
    private final BooleanSetting breakOnWorld = setting(new BooleanSetting("Break On World",
            "Also removes the web on your side right away.").setValue(true));

    public NoWebGrimBreak(ModeGroup group) {
        super(group, "Grim2365");
    }

    @Override
    public boolean handleEntityCollision(BlockPos pos) {
        if (breakOnWorld.isValue()) mc.world.setBlockState(pos, Blocks.AIR.getDefaultState());

        PlayerActionC2SPacket start = new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, Direction.DOWN);
        PlayerActionC2SPacket abort = new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, pos, Direction.DOWN);
        PlayerActionC2SPacket finish = new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos, Direction.DOWN);

        LbNet.send(start);
        LbNet.send(abort);
        LbNet.send(finish);

        return true;
    }
}
