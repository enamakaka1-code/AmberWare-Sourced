package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.Set;

public class HoleTP extends ModuleStructure {
    private final SliderSettings range = new SliderSettings("Range",
            "Highest drop it will snap you down, in blocks").range(1, 8).setValue(3);
    private final BooleanSetting safeOnly = new BooleanSetting("Safe Holes Only",
            "Only holes walled with obsidian or bedrock").setValue(true);
    private final BooleanSetting onlyFalling = new BooleanSetting("Only When Falling",
            "Won't pull you down while you are still going up").setValue(true);

    public HoleTP() {
        super("HoleTP", "Instantly drops you into a 1x1 hole below you", ModuleCategory.HVH);
        setSection("Movement");
        settings(range, safeOnly, onlyFalling);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || player.isOnGround()) return;
        if (player.hasVehicle() || player.isGliding() || player.getAbilities().flying) return;
        if (onlyFalling.isValue() && player.getVelocity().y > 0) return;

        Set<BlockPos> feet = HvhUtil.feetBlocks(player);
        if (feet.size() != 1) return;
        BlockPos column = feet.iterator().next();

        int maxDrop = range.getInt();
        for (int i = 0; i <= maxDrop + 1; i++) {
            BlockPos pos = column.down(i);
            if (mc.world.getBlockState(pos).isAir()) continue;
            if (i == 0) return;
            BlockPos hole = pos.up();
            if (!isHole(hole)) return;
            double drop = player.getY() - hole.getY();
            if (drop <= 0 || drop > maxDrop + 0.01) return;
            player.setVelocity(0, -(drop + 0.1), 0);
            return;
        }
    }

    private boolean isHole(BlockPos hole) {
        if (!mc.world.getBlockState(hole).isAir() || !mc.world.getBlockState(hole.up()).isAir()) return false;
        if (!isWall(hole.down())) return false;
        for (Direction d : Direction.Type.HORIZONTAL) {
            if (!isWall(hole.offset(d))) return false;
        }
        return true;
    }

    private boolean isWall(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        if (safeOnly.isValue()) {
            return state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK) || state.isOf(Blocks.CRYING_OBSIDIAN);
        }
        return state.isFullCube(mc.world, pos);
    }
}
