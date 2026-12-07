package amberware.modules.impl.render.breakindicators;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;

public final class BreakEntry {
    public final int breakerId;
    public final boolean own;
    public final BlockPos pos;
    public String name = "Unknown";

    public boolean live = true;
    public boolean broken;

    public int stage;
    public long stageAt;
    public long lastUpdate;
    public float stageMs;
    public boolean measured;

    public float target;
    public float shown;
    public float alpha;

    public BlockState state;
    public Block block;
    public double minX, minY, minZ, maxX = 1, maxY = 1, maxZ = 1;

    private int percent = -1;
    private String percentText = "";

    public BreakEntry(int breakerId, boolean own, BlockPos pos, BlockState state, BlockView world, int stage, long now) {
        this.breakerId = breakerId;
        this.own = own;
        this.pos = pos;
        this.stage = stage;
        this.stageAt = now;
        this.lastUpdate = now;
        shape(state, world);
    }

    public void shape(BlockState state, BlockView world) {
        this.state = state;
        this.block = state.getBlock();
        VoxelShape shape = state.getOutlineShape(world, pos);
        if (shape.isEmpty()) {
            minX = minY = minZ = 0;
            maxX = maxY = maxZ = 1;
            return;
        }
        Box box = shape.getBoundingBox();
        minX = box.minX;
        minY = box.minY;
        minZ = box.minZ;
        maxX = box.maxX;
        maxY = box.maxY;
        maxZ = box.maxZ;
    }

    public void advance(int next, long now) {
        if (next == stage) return;
        long elapsed = now - stageAt;
        if (next > stage && stage < 10 && elapsed > 25L) {
            float ms = elapsed / (float) (Math.min(next, 10) - stage);
            stageMs = measured ? stageMs * 0.5f + ms * 0.5f : ms;
            measured = true;
        }
        stage = next;
        stageAt = now;
    }

    public float predicted(long now) {
        if (stage >= 10) return 1f;
        float frac = stageMs > 0f ? Math.min(0.98f, (now - stageAt) / stageMs) : 0f;
        return (stage + frac) / 10f;
    }

    public String percentText() {
        int p = Math.round(MathHelper.clamp(shown, 0f, 1f) * 100f);
        if (p != percent) {
            percent = p;
            percentText = p + "%";
        }
        return percentText;
    }
}
