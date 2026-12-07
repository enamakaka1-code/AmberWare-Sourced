package amberware.modules.impl.render.cosmetics;

import amberware.util.render.fx.FxAnimation;
import amberware.util.render.fx.FxEasing;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.Collections;
import java.util.List;
import java.util.function.BiPredicate;

public final class LookedBlock {
    private final FxAnimation glide = new FxAnimation();
    private final FxAnimation presence = new FxAnimation();
    private BlockPos current;
    private BlockPos last;
    private Vec3d from = Vec3d.ZERO;
    private Vec3d to = Vec3d.ZERO;
    private List<Box> boxes = Collections.emptyList();

    public LookedBlock() {
        reset();
    }

    public void reset() {
        current = last = null;
        from = to = Vec3d.ZERO;
        boxes = Collections.emptyList();
        glide.set(1);
        presence.set(0);
    }

    public void update(BiPredicate<BlockPos, BlockState> filter, float maxDistance, float glideSeconds, float fadeSeconds) {
        MinecraftClient mc = MinecraftClient.getInstance();
        BlockPos looked = null;
        if (mc.world != null && mc.player != null && mc.crosshairTarget instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            BlockState state = mc.world.getBlockState(pos);
            boolean near = maxDistance <= 0 || mc.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos)) <= maxDistance * maxDistance;
            if (!state.isAir() && near && (filter == null || filter.test(pos, state))) {
                looked = pos;
                VoxelShape shape = state.getOutlineShape(mc.world, pos);
                if (shape.isEmpty()) shape = state.getCollisionShape(mc.world, pos);
                boxes = shape.isEmpty() ? Collections.singletonList(new Box(0, 0, 0, 1, 1, 1)) : shape.getBoundingBoxes();
            }
        }

        if (looked == null) {
            current = null;
            presence.run(0, fadeSeconds, FxEasing.QUAD_OUT, true);
        } else {
            if (!looked.equals(current)) {
                from = last == null || glideSeconds <= 0 ? Vec3d.of(looked) : origin();
                to = Vec3d.of(looked);
                current = last = looked;
                glide.set(0);
                glide.run(1, Math.max(0.001, glideSeconds), FxEasing.CUBIC_OUT);
            }
            presence.run(1, fadeSeconds, FxEasing.SINE_OUT, true);
        }
        glide.update();
        presence.update();
    }

    public Vec3d origin() {
        float t = glide.get();
        return new Vec3d(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t, from.z + (to.z - from.z) * t);
    }

    public float presence() {
        return Math.max(0f, presence.get());
    }

    public List<Box> boxes() {
        return boxes;
    }

    public BlockPos current() {
        return current;
    }

    public BlockPos last() {
        return last;
    }
}
