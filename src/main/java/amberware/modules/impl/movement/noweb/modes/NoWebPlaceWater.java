package amberware.modules.impl.movement.noweb.modes;

import amberware.events.api.EventHandler;
import amberware.events.api.types.EventType;
import amberware.events.impl.RotationUpdateEvent;
import amberware.events.impl.WorldChangeEvent;
import amberware.lb.LbModule;
import amberware.lb.LbNode;
import amberware.lb.LbRotations;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.noweb.NoWebMode;
import amberware.modules.impl.movement.noweb.NoWebPlacement;
import amberware.modules.impl.movement.noweb.NoWebPlacement.HotbarSlot;
import amberware.modules.impl.movement.noweb.NoWebPlacement.PlacementTarget;
import amberware.modules.impl.movement.noweb.TimedPickupTracker;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.math.TaskPriority;
import net.minecraft.block.BlockState;
import net.minecraft.block.CobwebBlock;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.attribute.EnvironmentAttributes;

import java.util.LinkedHashSet;
import java.util.function.Consumer;
import java.util.function.Function;

public class NoWebPlaceWater extends NoWebMode {
    private static final int MAX_TRACKED_WEBS = 8;
    private static final int PICKUP_TRACKER_CAPACITY = 16;
    private static final long SAME_WEB_RETRY_DELAY_MS = 250L;

    private static final Direction[] DIRECTIONS_EXCLUDING_DOWN = {
            Direction.UP, Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH
    };
    private static final Direction[] HORIZONTAL = {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST};

    private final BooleanSetting movementCorrection = setting(new BooleanSetting("Movement Correction",
            "Keeps your movement in line with the silent rotation.").setValue(true));
    private final Pickup pickup;

    private final TimedPickupTracker pickupTracker = new TimedPickupTracker(PICKUP_TRACKER_CAPACITY);
    private final LinkedHashSet<BlockPos> trackedWebs = new LinkedHashSet<>();

    private UseAction currentAction = null;
    private BlockPos lastSuccessfulWeb = null;
    private long lastSuccessfulAt = 0L;

    public NoWebPlaceWater(ModeGroup group) {
        super(group, "PlaceWater");
        pickup = new Pickup(module, this);
    }

    private static final class Pickup extends ToggleGroup {
        final SliderSettings minPickupSpan = setting(new SliderSettings("Min Pickup Span",
                "Shortest time before the water is picked up again, in seconds.").range(0.5f, 20.0f).setValue(0.8f));
        final SliderSettings maxPickupSpan = setting(new SliderSettings("Max Pickup Span",
                "Longest time the placed water is remembered for pickup, in seconds.").range(0.5f, 20.0f).setValue(3.0f));

        Pickup(LbModule module, LbNode parent) {
            super(module, parent, "Pickup", "Picks the placed water up again with an empty bucket.", true);
        }
    }

    private record UseAction(
            HotbarSlot slot,
            float yaw,
            float pitch,
            Function<BlockHitResult, BlockHitResult> resolveHitResult,
            Consumer<BlockHitResult> onSuccess
    ) {
    }

    @Override
    public void disable() {
        resetState();
    }

    @Override
    public boolean handleEntityCollision(BlockPos pos) {
        trackedWebs.add(pos.toImmutable());
        while (trackedWebs.size() > MAX_TRACKED_WEBS) {
            trackedWebs.removeFirst();
        }

        return false;
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent event) {
        resetState();
    }

    @EventHandler
    public void onRotationUpdate(RotationUpdateEvent event) {
        if (event.getType() != EventType.PRE) return;
        currentAction = null;

        if (waterEvaporates()) {
            return;
        }

        trackedWebs.removeIf(trackedPos -> !(mc.world.getBlockState(trackedPos).getBlock() instanceof CobwebBlock));

        long now = System.currentTimeMillis();
        UseAction placeAction = null;
        HotbarSlot waterSlot = NoWebPlacement.findClosestSlot(Items.WATER_BUCKET);
        if (waterSlot != null) {
            for (BlockPos webPos : trackedWebs) {
                if (webPos.equals(lastSuccessfulWeb) && now - lastSuccessfulAt <= SAME_WEB_RETRY_DELAY_MS) {
                    continue;
                }

                placeAction = buildPlaceAction(webPos, waterSlot);
                if (placeAction != null) break;
            }
        }

        currentAction = placeAction != null ? placeAction : buildPickupAction();

        UseAction action = currentAction;
        if (action == null) return;
        LbRotations.aim(module, action.yaw(), action.pitch(), movementCorrection.isValue(), TaskPriority.CRUCIAL_FOR_PLAYER_LIFE);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        UseAction action = currentAction;
        if (action == null) return;

        float yaw = LbRotations.serverYaw();
        float pitch = LbRotations.serverPitch();
        BlockHitResult resolvedHitResult = action.resolveHitResult().apply(
                NoWebPlacement.traceFromPlayer(yaw, pitch, RaycastContext.FluidHandling.NONE));
        if (resolvedHitResult == null) return;

        NoWebPlacement.withSlot(action.slot(), () -> NoWebPlacement.doPlacement(resolvedHitResult, yaw, pitch,
                action.slot().useHand(), () -> {
                    action.onSuccess().accept(resolvedHitResult);
                    return true;
                }));

        currentAction = null;
    }

    private boolean waterEvaporates() {
        return mc.world.getEnvironmentAttributes().getAttributeValue(EnvironmentAttributes.WATER_EVAPORATES_GAMEPLAY);
    }

    private UseAction buildPlaceAction(BlockPos webPos, HotbarSlot waterSlot) {
        Box webBox = new Box(webPos);
        Vec3d eyes = mc.player.getEyePos();

        if (webBox.contains(eyes)) {
            return buildDirectionalPlaceAction(webPos, waterSlot, DIRECTIONS_EXCLUDING_DOWN);
        } else if (eyes.y > webBox.maxY) {
            return buildTopPlaceAction(webPos, waterSlot);
        } else {
            return buildDirectionalPlaceAction(webPos, waterSlot, HORIZONTAL);
        }
    }

    private UseAction buildTopPlaceAction(BlockPos webPos, HotbarSlot waterSlot) {
        BlockPos targetPos = webPos.up();
        PlacementTarget plan = NoWebPlacement.planPlacementAtPos(targetPos, waterSlot);
        if (plan == null) return null;

        return new UseAction(
                waterSlot,
                plan.yaw(),
                plan.pitch(),
                rayTraceResult -> plan.doesCrosshairTargetMatchRequirements(rayTraceResult) ? rayTraceResult : null,
                hit -> {
                    markWebPlacementSuccess(webPos);
                    pickupTracker.record(targetPos);
                }
        );
    }

    private UseAction buildDirectionalPlaceAction(BlockPos webPos, HotbarSlot waterSlot, Direction[] directions) {
        Direction side = pickBestSide(webPos, directions);
        if (side == null) return null;
        Vec3d faceCenter = NoWebPlacement.centerOnSide(new Box(webPos), side);
        BlockHitResult fallbackHitResult = new BlockHitResult(faceCenter, side, webPos, false);
        float[] rotation = LbRotations.rotationTo(faceCenter);

        return new UseAction(
                waterSlot,
                rotation[0],
                rotation[1],
                rayTraceResult -> resolveDirectionalPlacementHitResult(rayTraceResult, webPos, side, fallbackHitResult),
                placementHitResult -> {
                    markWebPlacementSuccess(webPos);
                    recordDirectionalWaterCandidates(webPos, side, placementHitResult);
                }
        );
    }

    private UseAction buildPickupAction() {
        if (!pickup.enabled()) {
            return null;
        }

        float minSpan = Math.min(pickup.minPickupSpan.getValue(), pickup.maxPickupSpan.getValue());
        float maxSpan = Math.max(pickup.minPickupSpan.getValue(), pickup.maxPickupSpan.getValue());
        long pickupSpanStartMs = (long) (minSpan * 1000.0F);
        long pickupSpanEndMs = (long) (maxSpan * 1000.0F);

        pickupTracker.prune(pickupSpanEndMs, TimedPickupTracker.WATER);

        double range = mc.player.getBlockInteractionRange();
        double maxRangeSq = range * range;
        Vec3d eyes = mc.player.getEyePos();
        BlockPos pickupPos = pickupTracker.firstEligible(pickupSpanStartMs, pos -> new Box(pos).squaredMagnitude(eyes) <= maxRangeSq);
        if (pickupPos == null) return null;

        HotbarSlot bucketSlot = NoWebPlacement.findClosestSlot(Items.BUCKET);
        if (bucketSlot == null) return null;
        Vec3d pickupCenter = Vec3d.ofCenter(pickupPos);
        float[] rotation = LbRotations.rotationTo(pickupCenter);

        return new UseAction(
                bucketSlot,
                rotation[0],
                rotation[1],
                rayTraceResult -> resolvePickupHitResult(rayTraceResult, pickupPos, pickupCenter),
                hit -> pickupTracker.prune(0L, TimedPickupTracker.WATER)
        );
    }

    private void markWebPlacementSuccess(BlockPos webPos) {
        lastSuccessfulWeb = webPos;
        lastSuccessfulAt = System.currentTimeMillis();
        trackedWebs.remove(webPos);
    }

    private void recordDirectionalWaterCandidates(BlockPos webPos, Direction side, BlockHitResult placementHitResult) {
        BlockPos sidePos = webPos.offset(side);
        BlockPos inferredWaterPos = NoWebPlacement.targetBlockPos(placementHitResult);
        LinkedHashSet<BlockPos> candidates = new LinkedHashSet<>();
        candidates.add(inferredWaterPos);
        candidates.add(webPos);
        candidates.add(sidePos);

        for (Direction direction : Direction.values()) {
            candidates.add(webPos.offset(direction));
        }

        candidates.forEach(pickupTracker::record);
    }

    private BlockHitResult resolveDirectionalPlacementHitResult(BlockHitResult rayTraceResult, BlockPos webPos, Direction side,
                                                                BlockHitResult fallbackHitResult) {
        if (rayTraceResult.getType() != HitResult.Type.BLOCK) {
            return fallbackHitResult;
        }

        boolean directWebFace = rayTraceResult.getBlockPos().equals(webPos) && rayTraceResult.getSide() == side;
        boolean oppositeAdjacentFace = rayTraceResult.getBlockPos().equals(webPos.offset(side))
                && rayTraceResult.getSide() == side.getOpposite();

        return directWebFace || oppositeAdjacentFace ? rayTraceResult : fallbackHitResult;
    }

    private BlockHitResult resolvePickupHitResult(BlockHitResult rayTraceResult, BlockPos pickupPos, Vec3d pickupCenter) {
        BlockHitResult fluidTraceResult = NoWebPlacement.traceFromPlayer(LbRotations.serverYaw(), LbRotations.serverPitch(),
                RaycastContext.FluidHandling.SOURCE_ONLY);

        if (fluidTraceResult.getType() == HitResult.Type.BLOCK && fluidTraceResult.getBlockPos().equals(pickupPos)) {
            return fluidTraceResult;
        } else if (rayTraceResult.getType() == HitResult.Type.BLOCK && rayTraceResult.getBlockPos().equals(pickupPos)) {
            return rayTraceResult;
        } else if (rayTraceResult.getType() == HitResult.Type.BLOCK && NoWebPlacement.targetBlockPos(rayTraceResult).equals(pickupPos)) {
            return new BlockHitResult(pickupCenter, rayTraceResult.getSide().getOpposite(), pickupPos, false);
        } else {
            return new BlockHitResult(pickupCenter, Direction.UP, pickupPos, false);
        }
    }

    private Direction pickBestSide(BlockPos webPos, Direction[] directions) {
        Vec3d look = mc.player.getRotationVector();
        Direction best = null;
        double bestDot = Double.NEGATIVE_INFINITY;
        for (Direction side : directions) {
            BlockState adjacentState = mc.world.getBlockState(webPos.offset(side));
            if (!(adjacentState.isAir() || adjacentState.getFluidState().isEqualAndStill(Fluids.LAVA))) continue;

            double dot = look.dotProduct(side.getDoubleVector());
            if (best == null || dot > bestDot) {
                best = side;
                bestDot = dot;
            }
        }
        return best;
    }

    private void resetState() {
        currentAction = null;
        trackedWebs.clear();
        pickupTracker.clear();
    }
}
