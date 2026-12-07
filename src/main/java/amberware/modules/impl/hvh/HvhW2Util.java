package amberware.modules.impl.hvh;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

final class HvhW2Util {
    private static final MinecraftClient mc = MinecraftClient.getInstance();

    private HvhW2Util() {
    }

    static boolean clickFace(BlockPos block, Direction face, Hand hand, boolean rotate) {
        Vec3d hit = Vec3d.ofCenter(block).add(Vec3d.of(face.getVector()).multiply(0.5));
        if (rotate) HvhUtil.lookAt(hit);
        boolean accepted = mc.interactionManager.interactBlock(mc.player, hand,
                new BlockHitResult(hit, face, block, false)).isAccepted();
        if (accepted) mc.player.swingHand(hand);
        return accepted;
    }

    static boolean clickFacingFace(BlockPos block, Hand hand, boolean rotate) {
        Direction face = Direction.getFacing(mc.player.getEyePos().subtract(Vec3d.ofCenter(block)));
        return clickFace(block, face, hand, rotate);
    }

    static boolean ringSolid(BlockPos pos) {
        for (Direction d : Direction.Type.HORIZONTAL) {
            if (mc.world.getBlockState(pos.offset(d)).isReplaceable()) return false;
        }
        return true;
    }

    static boolean columnAir(BlockPos from, BlockPos to) {
        for (int y = from.getY(); y <= to.getY(); y++) {
            if (!mc.world.getBlockState(new BlockPos(from.getX(), y, from.getZ())).isAir()) return false;
        }
        return true;
    }

    static boolean ensureSupport(BlockPos pos, int supportSlot, double range, boolean rotate) {
        if (HvhUtil.placeSide(pos) != null) return true;
        if (supportSlot == -1) return false;
        for (Direction d : Direction.Type.HORIZONTAL) {
            BlockPos support = pos.offset(d);
            if (!HvhUtil.inReach(support, range) || !HvhUtil.canPlace(support) || HvhUtil.placeSide(support) == null) continue;
            HvhUtil.select(supportSlot);
            if (HvhUtil.place(support, Hand.MAIN_HAND, rotate)) return true;
        }
        return false;
    }
}
