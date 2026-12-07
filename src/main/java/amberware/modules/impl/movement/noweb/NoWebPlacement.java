package amberware.modules.impl.movement.noweb;

import amberware.lb.LbRotations;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.SideShapeType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;

import java.util.function.BooleanSupplier;

public final class NoWebPlacement {
    private static final double FACE_HIT_EPSILON = 1.0E-7;

    private NoWebPlacement() {
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    public record HotbarSlot(int hotbarIndex) {
        public static final HotbarSlot OFFHAND = new HotbarSlot(-1);

        public boolean isOffHand() {
            return hotbarIndex < 0;
        }

        public Hand useHand() {
            return isOffHand() ? Hand.OFF_HAND : Hand.MAIN_HAND;
        }

        public ItemStack itemStack() {
            ClientPlayerEntity player = mc().player;
            if (player == null) return ItemStack.EMPTY;
            return isOffHand() ? player.getOffHandStack() : player.getInventory().getStack(hotbarIndex);
        }
    }

    public static HotbarSlot findClosestSlot(Item item) {
        ClientPlayerEntity player = mc().player;
        if (player == null) return null;
        int selected = player.getInventory().getSelectedSlot();

        HotbarSlot candidate = null;
        int candidateRank = 0;
        for (int index = -1; index < 9; index++) {
            HotbarSlot slot = new HotbarSlot(index);
            if (!slot.itemStack().isOf(item)) continue;

            int rank = index < 0 ? Integer.MIN_VALUE + 1 : index == selected ? Integer.MIN_VALUE : Math.abs(selected - index);
            if (candidate == null || rank < candidateRank) {
                candidate = slot;
                candidateRank = rank;
            }
        }
        return candidate;
    }

    public record PlacementTarget(BlockPos interactedBlockPos, BlockPos placedBlock, Direction direction,
                                  Vec3d interactionPoint, double minPlacementY, float yaw, float pitch) {
        public boolean doesCrosshairTargetMatchRequirements(BlockHitResult crosshairTarget) {
            if (crosshairTarget.getType() != HitResult.Type.BLOCK) return false;
            if (!crosshairTarget.getBlockPos().equals(interactedBlockPos)) return false;
            if (crosshairTarget.getSide() != direction) return false;
            return !(crosshairTarget.getPos().y < minPlacementY - FACE_HIT_EPSILON);
        }
    }

    public static PlacementTarget planPlacementAtPos(BlockPos pos, HotbarSlot slot) {
        ClientPlayerEntity player = mc().player;
        if (player == null || mc().world == null) return null;

        if (mc().world.getBlockState(pos).isSideSolid(mc().world, pos, Direction.UP, SideShapeType.CENTER)) {
            return null;
        }

        Vec3d eyePos = player.getEyePos();
        ItemStack stack = slot.itemStack();
        ShapeContext context = ShapeContext.of(player);
        VoxelShape targetShape = mc().world.getBlockState(pos).getOutlineShape(mc().world, pos, context);

        Plan best = null;
        double bestFacing = Double.NEGATIVE_INFINITY;

        for (Direction direction : Direction.values()) {
            BlockPos neighbour = pos.offset(direction.getOpposite());
            VoxelShape neighbourShape = mc().world.getBlockState(neighbour).getOutlineShape(mc().world, neighbour, context);

            for (int i = 0; i < 2; i++) {
                BlockPos clicked = i == 0 ? neighbour : pos;
                VoxelShape shape = i == 0 ? neighbourShape : targetShape;
                if (shape.isEmpty()) continue;

                Plan plan = findTargetPlan(clicked, direction, pos, shape, eyePos, stack);
                if (plan == null) continue;

                Vec3d toEye = eyePos.subtract(plan.interactionPoint);
                double facing = toEye.dotProduct(Vec3d.of(direction.getVector())) / toEye.length();
                if (facing < 0.0) continue;

                if (facing > bestFacing) {
                    best = plan;
                    bestFacing = facing;
                }
            }
        }

        if (best == null) return null;
        float[] rotation = LbRotations.rotationTo(best.interactionPoint);
        return new PlacementTarget(best.clicked, pos, best.direction, best.interactionPoint,
                best.faceFrom.y + best.clicked.getY(), rotation[0], rotation[1]);
    }

    private record Plan(BlockPos clicked, Direction direction, Vec3d interactionPoint, Vec3d faceFrom) {
    }

    private static Plan findTargetPlan(BlockPos clicked, Direction direction, BlockPos posToInvestigate, VoxelShape outlineShape,
                                       Vec3d eyePos, ItemStack stack) {
        Vec3d normal = Vec3d.of(direction.getVector());
        double eyeNormal = eyePos.subtract(Vec3d.of(clicked)).dotProduct(normal);

        Vec3d bestPoint = null;
        Vec3d bestFrom = null;
        for (Box box : outlineShape.getBoundingBoxes()) {
            Vec3d[] face = face(direction, box);
            Vec3d[] searchFace = face;

            if (searchFace[1].y >= 0.9) {
                Vec3d[] truncated = {
                        new Vec3d(searchFace[0].x, Math.max(searchFace[0].y, 0.51), searchFace[0].z),
                        new Vec3d(searchFace[1].x, Math.max(searchFace[1].y, 0.51), searchFace[1].z)
                };
                searchFace = MathHelper.approximatelyEquals(area(truncated), 0.0) ? face : truncated;
            }

            if (eyeNormal - searchFace[0].dotProduct(normal) < 0.0) {
                continue;
            }

            Vec3d point = searchFace[0].lerp(searchFace[1], 0.5);
            if (bestPoint == null || comparePoints(direction, point, bestPoint) > 0) {
                bestPoint = point;
                bestFrom = face[0];
            }
        }
        if (bestPoint == null) return null;

        Vec3d interactionPoint = bestPoint.add(Vec3d.of(clicked));

        Vec3d eyeLocal = eyePos.subtract(Vec3d.of(clicked));
        boolean inside = false;
        for (Box box : outlineShape.getBoundingBoxes()) {
            if (box.contains(eyeLocal)) {
                inside = true;
                break;
            }
        }
        ClientPlayerEntity player = mc().player;
        ItemPlacementContext placementContext = new ItemPlacementContext(player, Hand.MAIN_HAND, stack,
                new BlockHitResult(interactionPoint, direction, clicked, inside));
        if (!placementContext.getBlockPos().equals(posToInvestigate) || !placementContext.canPlace()) {
            return null;
        }

        return new Plan(clicked, direction, interactionPoint, bestFrom);
    }

    private static int comparePoints(Direction direction, Vec3d a, Vec3d b) {
        Vec3d normal = Vec3d.of(direction.getVector());
        int byCenter = Double.compare(a.subtract(0.5, 0.5, 0.5).multiply(normal).lengthSquared(),
                b.subtract(0.5, 0.5, 0.5).multiply(normal).lengthSquared());
        return byCenter != 0 ? byCenter : Double.compare(a.y, b.y);
    }

    private static Vec3d[] face(Direction direction, Box box) {
        return switch (direction) {
            case DOWN -> new Vec3d[]{new Vec3d(box.minX, box.minY, box.minZ), new Vec3d(box.maxX, box.minY, box.maxZ)};
            case UP -> new Vec3d[]{new Vec3d(box.minX, box.maxY, box.minZ), new Vec3d(box.maxX, box.maxY, box.maxZ)};
            case SOUTH -> new Vec3d[]{new Vec3d(box.minX, box.minY, box.maxZ), new Vec3d(box.maxX, box.maxY, box.maxZ)};
            case NORTH -> new Vec3d[]{new Vec3d(box.minX, box.minY, box.minZ), new Vec3d(box.maxX, box.maxY, box.minZ)};
            case EAST -> new Vec3d[]{new Vec3d(box.maxX, box.minY, box.minZ), new Vec3d(box.maxX, box.maxY, box.maxZ)};
            case WEST -> new Vec3d[]{new Vec3d(box.minX, box.minY, box.minZ), new Vec3d(box.minX, box.maxY, box.maxZ)};
        };
    }

    private static double area(Vec3d[] face) {
        double dx = face[1].x - face[0].x, dy = face[1].y - face[0].y, dz = face[1].z - face[0].z;
        return dx * dy + dy * dz + dx * dz;
    }

    public static Vec3d centerOnSide(Box box, Direction side) {
        double cx = box.minX + box.getLengthX() * 0.5;
        double cy = box.minY + box.getLengthY() * 0.5;
        double cz = box.minZ + box.getLengthZ() * 0.5;
        return switch (side) {
            case DOWN -> new Vec3d(cx, box.minY, cz);
            case UP -> new Vec3d(cx, box.maxY, cz);
            case NORTH -> new Vec3d(cx, cy, box.minZ);
            case SOUTH -> new Vec3d(cx, cy, box.maxZ);
            case WEST -> new Vec3d(box.minX, cy, cz);
            case EAST -> new Vec3d(box.maxX, cy, cz);
        };
    }

    public static BlockHitResult traceFromPlayer(float yaw, float pitch, RaycastContext.FluidHandling fluid) {
        ClientPlayerEntity player = mc().player;
        double range = Math.max(player.getBlockInteractionRange(), player.getEntityInteractionRange());
        Vec3d start = player.getCameraPosVec(1f);
        Vec3d direction = Vec3d.fromPolar(pitch, yaw);
        Vec3d end = start.add(direction.x * range, direction.y * range, direction.z * range);
        Entity entity = mc().getCameraEntity() != null ? mc().getCameraEntity() : player;
        return mc().world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.OUTLINE, fluid, entity));
    }

    public static BlockPos targetBlockPos(BlockHitResult hit) {
        return hit.getBlockPos().offset(hit.getSide());
    }

    public static void doPlacement(BlockHitResult hitResult, float yaw, float pitch, Hand hand, BooleanSupplier onSuccess) {
        ClientPlayerEntity player = mc().player;
        ItemStack stack = player.getStackInHand(hand);
        int count = stack.getCount();

        ActionResult useItemOnResult = mc().interactionManager.interactBlock(player, hand, hitResult);

        if (useItemOnResult instanceof ActionResult.Fail) {
            return;
        }

        if (useItemOnResult instanceof ActionResult.Pass) {
            if (!stack.isEmpty()) {
                ActionResult useItemResult = interactItem(hand, yaw, pitch);
                if (useItemResult instanceof ActionResult.Success success) {
                    if (success.swingSource() == ActionResult.SwingSource.CLIENT && onSuccess.getAsBoolean()) {
                        player.swingHand(hand);
                    }

                    mc().gameRenderer.firstPersonRenderer.resetEquipProgress(hand);
                }
            }
            return;
        }

        if (useItemOnResult.isAccepted()) {
            boolean wasStackUsed = !stack.isEmpty() && (stack.getCount() != count || player.isInCreativeMode());

            if (useItemOnResult instanceof ActionResult.Success success && success.swingSource() != ActionResult.SwingSource.CLIENT) {
                return;
            }

            if (onSuccess.getAsBoolean()) {
                player.swingHand(hand);
            }

            if (wasStackUsed) {
                mc().gameRenderer.firstPersonRenderer.resetEquipProgress(hand);
            }
        }
    }

    private static ActionResult interactItem(Hand hand, float yaw, float pitch) {
        ClientPlayerEntity player = mc().player;
        float oldYaw = player.getYaw();
        float oldPitch = player.getPitch();
        player.setYaw(yaw);
        player.setPitch(pitch);
        try {
            return mc().interactionManager.interactItem(player, hand);
        } finally {
            player.setYaw(oldYaw);
            player.setPitch(oldPitch);
        }
    }

    public static void withSlot(HotbarSlot slot, Runnable action) {
        ClientPlayerEntity player = mc().player;
        if (slot.isOffHand() || player.getInventory().getSelectedSlot() == slot.hotbarIndex()) {
            action.run();
            return;
        }

        int previous = player.getInventory().getSelectedSlot();
        player.getInventory().setSelectedSlot(slot.hotbarIndex());
        try {
            action.run();
        } finally {
            player.getInventory().setSelectedSlot(previous);
        }
    }
}
