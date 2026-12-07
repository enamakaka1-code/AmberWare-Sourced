package amberware.modules.impl.movement.safewalk;

import amberware.events.api.EventManager;
import amberware.lb.DirectionalInput;
import amberware.lb.LbMove;
import amberware.modules.impl.movement.safewalk.event.LbPlayerSafeWalkEvent;
import amberware.util.player.PlayerSimulation;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class SafeWalkEdge {
    private SafeWalkEdge() {
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    public static PlayerSimulation.SimulatedPlayerInput simulatedInput(DirectionalInput input, boolean jump, boolean sprint, boolean sneak) {
        PlayerSimulation.SimulatedPlayerInput simulatedInput = PlayerSimulation.SimulatedPlayerInput.fromClientPlayer(
                new PlayerInput(input.forwards(), input.backwards(), input.left(), input.right(), jump, sneak, sprint));

        LbPlayerSafeWalkEvent safeWalkEvent = new LbPlayerSafeWalkEvent();
        EventManager.callEvent(safeWalkEvent);
        if (safeWalkEvent.isSafeWalk()) {
            simulatedInput.forceSafeWalk = true;
        }

        return simulatedInput;
    }

    public static Vec3d simulateNextTickPos() {
        ClientPlayerEntity player = mc().player;
        PlayerInput current = player.input.playerInput;
        PlayerSimulation simulation = PlayerSimulation.fromClientPlayer(
                simulatedInput(DirectionalInput.of(current), current.jump(), player.isSprinting(), player.isSneaking()));
        simulation.tick();
        return simulation.pos;
    }

    public static boolean wouldBeCloseToFallOff(Vec3d position) {
        ClientPlayerEntity player = mc().player;
        Box hitbox = player.getDimensions(player.getPose())
                .getBoxAt(position)
                .expand(-0.05, 0.0, -0.05)
                .offset(0.0, player.fallDistance - player.getStepHeight(), 0.0);

        return player.getEntityWorld().isSpaceEmpty(player, hitbox);
    }

    public static boolean isCloseToEdge(DirectionalInput directionalInput, double distance) {
        ClientPlayerEntity player = mc().player;
        return isCloseToEdge(directionalInput, distance, player.getEntityPos());
    }

    public static boolean isCloseToEdge(DirectionalInput directionalInput, double distance, Vec3d pos) {
        ClientPlayerEntity player = mc().player;

        PlayerSimulation.SimulatedPlayerInput simulatedInput =
                simulatedInput(directionalInput, false, player.isSprinting(), false);

        PlayerSimulation simulatedPlayer = PlayerSimulation.fromClientPlayer(simulatedInput);
        simulatedPlayer.pos = pos;
        simulatedPlayer.tick();

        Vec3d nextVelocity = simulatedPlayer.velocity;
        Vec3d direction;
        if (nextVelocity.horizontalLengthSquared() > 0.003 * 0.003) {
            direction = new Vec3d(nextVelocity.x, 0.0, nextVelocity.z).normalize();
        } else {
            float movementYaw = LbMove.movementDirection(directionalInput);
            direction = Vec3d.fromPolar(0.0F, movementYaw);
        }

        Vec3d from = pos.add(0.0, -0.1, 0.0);
        Vec3d to = fma(from, distance, direction);

        if (findEdgeCollision(from, to, 0.5F) != null) {
            return true;
        }

        Vec3d playerPosInTwoTicks = simulatedPlayer.pos.add(nextVelocity.x, 0.0, nextVelocity.z);

        return wouldBeCloseToFallOff(pos) || wouldBeCloseToFallOff(playerPosInTwoTicks);
    }

    private static Vec3d fma(Vec3d base, double scale, Vec3d other) {
        return new Vec3d(Math.fma(scale, other.x, base.x), Math.fma(scale, other.y, base.y), Math.fma(scale, other.z, base.z));
    }

    public static Vec3d findEdgeCollision(Vec3d from, Vec3d to, float allowedDropDown) {
        Vec3d lineVec = to.subtract(from);
        if (lineVec.lengthSquared() <= 1.0E-12) {
            return null;
        }

        List<Box> boundingBoxes = collectCollisionBoundingBoxes(from, to, allowedDropDown);

        Vec3d currentFrom = from;

        Vec3d extendedFrom = fma(from, -1000.0, lineVec);
        Vec3d extendedTo = fma(to, 1000.0, lineVec);

        Set<Box> boxesContainingFrom = new HashSet<>();
        while (true) {
            boxesContainingFrom.clear();
            for (Box box : boundingBoxes) {
                if (box.contains(currentFrom)) {
                    boxesContainingFrom.add(box);
                }
            }

            if (boxesContainingFrom.isEmpty()) {
                return currentFrom;
            }

            for (Box box : boxesContainingFrom) {
                if (box.contains(to)) {
                    return null;
                }
            }

            Vec3d best = null;
            double bestDistance = Double.MAX_VALUE;
            for (Box box : boxesContainingFrom) {
                Optional<Vec3d> result = box.raycast(extendedTo, extendedFrom);
                if (result.isEmpty()) continue;
                double distance = result.get().squaredDistanceTo(to);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = result.get();
                }
            }

            if (best == null) {
                return null;
            }

            currentFrom = best;
            boundingBoxes.removeAll(boxesContainingFrom);
        }
    }

    private static List<Box> collectCollisionBoundingBoxes(Vec3d from, Vec3d to, float allowedDropDown) {
        ClientPlayerEntity player = mc().player;
        EntityDimensions playerDims = player.getDimensions(EntityPose.STANDING);

        Box fromBox = playerDims.getBoxAt(from);
        Box toBox = playerDims.getBoxAt(to);

        Box unionBox = fromBox.union(toBox);

        BlockPos fromBlockPos = BlockPos.ofFloored(
                unionBox.minX - 0.3 - 1.0E-7,
                unionBox.minY - allowedDropDown - 1.0E-7,
                unionBox.minZ - 0.3 - 1.0E-7
        );
        BlockPos toBlockPos = BlockPos.ofFloored(
                unionBox.maxX + 0.3 + 1.0E-7,
                unionBox.minY + 1.0E-7,
                unionBox.maxZ + 0.3 + 1.0E-7
        );

        Vec3d lineVec = to.subtract(from);
        Vec3d extendedFrom = fma(from, -1000.0, lineVec);
        Vec3d extendedTo = fma(to, 1000.0, lineVec);

        List<Box> foundBoxes = new ArrayList<>();

        World world = mc().world;

        for (BlockPos pos : BlockPos.iterate(fromBlockPos, toBlockPos)) {
            BlockState state = world.getBlockState(pos);

            VoxelShape collisionShape = state.getCollisionShape(world, pos);

            int px = pos.getX(), py = pos.getY(), pz = pos.getZ();
            collisionShape.forEachBox((minX, minY, minZ, maxX, maxY, maxZ) -> {
                Box adjustedBox = new Box(
                        minX - 0.3,
                        minY - 1.0,
                        minZ - 0.3,
                        maxX + 0.3,
                        maxY + allowedDropDown + 0.05,
                        maxZ + 0.3
                ).offset(px, py, pz);

                if (adjustedBox.raycast(extendedFrom, extendedTo).isEmpty()) {
                    return;
                }

                foundBoxes.add(adjustedBox);
            });
        }

        return foundBoxes;
    }

    public static float getDegreesRelativeToView(Vec3d positionRelativeToPlayer, float yaw) {
        float optimalYaw = (float) Math.toDegrees(Math.atan2(-positionRelativeToPlayer.x, positionRelativeToPlayer.z));
        float currentYaw = MathHelper.wrapDegrees(yaw);

        return MathHelper.wrapDegrees(optimalYaw - currentYaw);
    }

    public static DirectionalInput getDirectionalInputForDegrees(DirectionalInput directionalInput, float dgs, float deadAngle) {
        boolean forwards = directionalInput.forwards();
        boolean backwards = directionalInput.backwards();
        boolean left = directionalInput.left();
        boolean right = directionalInput.right();

        if (dgs > -90.0F + deadAngle && dgs < 90.0F - deadAngle) {
            forwards = true;
        } else if (dgs < -90.0F - deadAngle || dgs > 90.0F + deadAngle) {
            backwards = true;
        }

        if (dgs > 0.0F + deadAngle && dgs < 180.0F - deadAngle) {
            right = true;
        } else if (dgs > -180.0F + deadAngle && dgs < 0.0F - deadAngle) {
            left = true;
        }

        return new DirectionalInput(forwards, backwards, left, right);
    }
}
