package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;

public class BurrowBreaker extends ModuleStructure {
    private final SliderSettings targetRange = new SliderSettings("Target Range", "How close an enemy has to be").range(2f, 8f).setValue(5f);
    private final SliderSettings mineRange = new SliderSettings("Mine Range", "How far from your eyes it mines").range(2f, 6f).setValue(4.5f);
    private final SliderSettings breakAt = new SliderSettings("Break At", "Progress at which it finishes mining (vanilla servers accept 0.7 and up)").range(0.7f, 1f).setValue(1f);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had once the block breaks").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards the block when mining it").setValue(true);

    private final HvhBlockMiner miner = new HvhBlockMiner();

    public BurrowBreaker() {
        super("BurrowBreaker", "Mines the block an enemy is burrowed in", ModuleCategory.HVH);
        setSection("Crystal");
        settings(targetRange, mineRange, breakAt, switchBack, rotate);
    }

    @Override
    public void activate() {
        miner.reset();
    }

    @Override
    public void deactivate() {
        miner.abort();
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
            miner.reset();
            return;
        }
        if (miner.isMining()) {
            miner.tick(mineRange.getValue(), breakAt.getValue(), rotate.isValue(), switchBack.isValue());
            return;
        }

        PlayerEntity target = HvhUtil.nearestEnemy(targetRange.getValue());
        if (target == null) return;

        for (BlockPos pos : HvhUtil.feetBlocks(target)) {
            if (isBurrow(pos, target) && HvhUtil.inReach(pos, mineRange.getValue())) {
                miner.start(pos, rotate.isValue());
                return;
            }
        }
    }

    private boolean isBurrow(BlockPos pos, PlayerEntity target) {
        BlockState state = mc.world.getBlockState(pos);
        if (state.isAir() || state.isReplaceable()) return false;
        if (state.getHardness(mc.world, pos) < 0f) return false;
        VoxelShape shape = state.getCollisionShape(mc.world, pos);
        return !shape.isEmpty() && pos.getY() + shape.getMax(Direction.Axis.Y) > target.getY() + 0.01;
    }
}
