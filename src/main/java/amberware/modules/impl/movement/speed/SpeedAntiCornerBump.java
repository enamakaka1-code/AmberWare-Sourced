package amberware.modules.impl.movement.speed;

import amberware.lb.DirectionalInput;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public final class SpeedAntiCornerBump {
    private SpeedAntiCornerBump() {
    }

    public static boolean shouldDelayJump() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player.isTouchingWater() || player.isInLava()) return false;

        SpeedSimulatedPlayer.Input input = SpeedSimulatedPlayer.Input.fromClientPlayer(DirectionalInput.of(player.input));
        input.jumping = true;

        SpeedSimulatedPlayer simulatedPlayer = SpeedSimulatedPlayer.fromClientPlayer(input);
        return getSuggestedJumpDelay(simulatedPlayer, 2) != null;
    }

    private static Integer getSuggestedJumpDelay(SpeedSimulatedPlayer simulatedPlayer, int n) {
        int jumpCount = 1;
        Vec3d lastGroundPos = simulatedPlayer.pos;

        for (int tickIdx = 0; tickIdx <= 65; tickIdx++) {
            simulatedPlayer.tick();

            if (simulatedPlayer.onGround) {
                if (jumpCount++ >= n) break;
                lastGroundPos = simulatedPlayer.pos;
            }

            if (simulatedPlayer.horizontalCollision) {
                if (jumpCount == 1 && simulatedPlayer.velocity.y > 0.0) return null;
                if (!canJumpOnBlock(simulatedPlayer.pos, lastGroundPos)) return null;
                return tickIdx;
            }
        }
        return null;
    }

    public static boolean canJumpOnBlock(Vec3d collidingPos, Vec3d lastGroundPos) {
        MinecraftClient mc = MinecraftClient.getInstance();
        EntityDimensions playerDims = mc.player.getDimensions(EntityPose.STANDING);
        Box box = playerDims.getBoxAt(collidingPos);
        BlockPos blockPos = BlockPos.ofFloored(box.minX - 1.0E-7, collidingPos.y, box.minZ - 1.0E-7);
        BlockPos blockPos2 = BlockPos.ofFloored(box.maxX + 1.0E-7, collidingPos.y, box.maxZ + 1.0E-7);

        if (!mc.world.isRegionLoaded(blockPos, blockPos2)) return false;

        BlockPos.Mutable jumpOnPos = new BlockPos.Mutable(0, blockPos.getY(), 0);
        for (int x = blockPos.getX(); x <= blockPos2.getX(); x++) {
            for (int z = blockPos.getZ(); z <= blockPos2.getZ(); z++) {
                jumpOnPos.set(x, blockPos.getY(), z);
                BlockState jumpOnState = mc.world.getBlockState(jumpOnPos);

                if (jumpOnPos.getY() + 1 - lastGroundPos.y > 1.3) continue;
                if (!shouldJumpOnBlock(jumpOnPos, jumpOnState, box)) continue;

                BlockPos oneAbove = jumpOnPos.up(1);
                BlockPos twoAbove = jumpOnPos.up(2);

                Box consideredBox = playerDims.getBoxAt(collidingPos.x, jumpOnPos.getY() + 1.0, collidingPos.z);

                boolean canEnterBlockAbove = canPlayerEnterBlockPos(oneAbove, mc.world.getBlockState(oneAbove), consideredBox, true);
                boolean canEnterBlockTwoAbove = canPlayerEnterBlockPos(twoAbove, mc.world.getBlockState(twoAbove), consideredBox, false);
                if (!canEnterBlockAbove || !canEnterBlockTwoAbove) continue;

                return true;
            }
        }
        return false;
    }

    public static boolean shouldJumpOnBlock(BlockPos pos, BlockState blockState, Box playerBox) {
        var collisionShape = blockState.getCollisionShape(MinecraftClient.getInstance().world, pos);
        Box extendedPlayerBox = playerBox.expand(0.01, 0.01, 0.01);
        for (Box box : collisionShape.getBoundingBoxes()) {
            if (box.offset(pos).intersects(extendedPlayerBox) && box.maxY > 0.5) return true;
        }
        return false;
    }

    public static boolean canPlayerEnterBlockPos(BlockPos pos, BlockState blockState, Box playerBox, boolean tolerateLowBoundingBoxes) {
        var collisionShape = blockState.getCollisionShape(MinecraftClient.getInstance().world, pos);
        Box extendedPlayerBox = playerBox.expand(0.01, 0.01, 0.01);
        for (Box box : collisionShape.getBoundingBoxes()) {
            if (tolerateLowBoundingBoxes && box.maxY <= 0.2) continue;
            if (box.offset(pos).intersects(extendedPlayerBox)) return false;
        }
        return true;
    }
}
