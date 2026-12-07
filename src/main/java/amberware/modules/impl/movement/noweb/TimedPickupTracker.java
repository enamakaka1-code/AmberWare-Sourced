package amberware.modules.impl.movement.noweb;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.fluid.Fluids;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayDeque;
import java.util.function.Predicate;

public final class TimedPickupTracker {
    private record TrackedPos(BlockPos pos, long timestamp) {
    }

    public static final Predicate<BlockPos> WATER = pos -> {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return false;
        BlockState state = mc.world.getBlockState(pos);
        return state.getFluidState().isEqualAndStill(Fluids.WATER);
    };

    private final int capacity;
    private final ArrayDeque<TrackedPos> trackedPositions;

    public TimedPickupTracker(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity must be positive.");
        this.capacity = capacity;
        this.trackedPositions = new ArrayDeque<>(capacity);
    }

    public void clear() {
        trackedPositions.clear();
    }

    public void record(BlockPos pos) {
        trackedPositions.addLast(new TrackedPos(pos.toImmutable(), System.currentTimeMillis()));

        while (trackedPositions.size() > capacity) {
            trackedPositions.removeFirst();
        }
    }

    public void prune(long maxDelayMs, Predicate<BlockPos> isPickupable) {
        long now = System.currentTimeMillis();
        trackedPositions.removeIf(tracked -> now - tracked.timestamp() > maxDelayMs || !isPickupable.test(tracked.pos()));
    }

    public BlockPos firstEligible(long minDelayMs, Predicate<BlockPos> predicate) {
        long now = System.currentTimeMillis();
        for (TrackedPos tracked : trackedPositions) {
            if (now - tracked.timestamp() > minDelayMs && predicate.test(tracked.pos())) {
                return tracked.pos();
            }
        }
        return null;
    }
}
