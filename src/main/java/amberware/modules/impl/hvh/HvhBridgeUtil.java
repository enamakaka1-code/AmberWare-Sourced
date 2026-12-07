package amberware.modules.impl.hvh;

import net.minecraft.block.Block;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.FallingBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

final class HvhBridgeUtil {
    private static final MinecraftClient mc = MinecraftClient.getInstance();

    private HvhBridgeUtil() {
    }

    static boolean isBridgeBlock(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)) return false;
        Block block = item.getBlock();
        if (block instanceof FallingBlock || block instanceof BlockWithEntity) return false;
        return block.getDefaultState().isFullCube(mc.world, BlockPos.ORIGIN);
    }

    static int findBlockSlot() {
        int held = HvhUtil.selectedSlot();
        if (isBridgeBlock(mc.player.getInventory().getStack(held))) return held;
        for (int slot = 0; slot < 9; slot++) {
            if (isBridgeBlock(mc.player.getInventory().getStack(slot))) return slot;
        }
        return -1;
    }

    static boolean placeable(BlockPos pos) {
        return HvhUtil.canPlace(pos) && HvhUtil.placeSide(pos) != null;
    }

    static int placeWithSupport(BlockPos pos, int slot, double range, boolean rotate, double jitter, int maxBlocks) {
        if (maxBlocks <= 0 || !HvhUtil.canPlace(pos) || !HvhUtil.inReach(pos, range)) return 0;
        if (HvhUtil.placeSide(pos) != null) return place(pos, slot, rotate, jitter) ? 1 : 0;
        for (Direction d : Direction.Type.HORIZONTAL) {
            BlockPos support = pos.offset(d);
            if (!placeable(support) || !HvhUtil.inReach(support, range)) continue;
            if (!place(support, slot, rotate, jitter)) continue;
            if (maxBlocks < 2) return 1;
            return place(pos, slot, rotate, jitter) ? 2 : 1;
        }
        return 0;
    }

    static boolean place(BlockPos pos, int slot, boolean rotate, double jitter) {
        Direction side = HvhUtil.placeSide(pos);
        if (side == null) return false;
        HvhUtil.select(slot);
        if (jitter <= 0) return HvhUtil.place(pos, Hand.MAIN_HAND, rotate);

        BlockPos neighbour = pos.offset(side);
        Direction face = side.getOpposite();
        Vec3d hit = Vec3d.ofCenter(neighbour).add(Vec3d.of(face.getVector()).multiply(0.5));
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double limit = MathHelper.clamp(jitter, 0.0, 0.45);
        double rx = face.getOffsetX() == 0 ? random.nextDouble(-limit, limit) : 0.0;
        double ry = face.getOffsetY() == 0 ? random.nextDouble(-limit, limit) : 0.0;
        double rz = face.getOffsetZ() == 0 ? random.nextDouble(-limit, limit) : 0.0;
        hit = hit.add(rx, ry, rz);

        if (rotate) HvhUtil.lookAt(hit);
        boolean accepted = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND,
                new BlockHitResult(hit, face, neighbour, false)).isAccepted();
        if (accepted) mc.player.swingHand(Hand.MAIN_HAND);
        return accepted;
    }
}
