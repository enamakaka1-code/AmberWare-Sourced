package amberware.modules.impl.hvh;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

final class HvhBlockMiner {
    private static final MinecraftClient mc = MinecraftClient.getInstance();

    private BlockPos pos;
    private Direction side;
    private float progress;
    private int previousSlot = -1;

    boolean isMining() {
        return pos != null;
    }

    BlockPos pos() {
        return pos;
    }

    void start(BlockPos target, boolean rotate) {
        if (pos != null) abort();
        BlockState state = mc.world.getBlockState(target);
        int tool = bestTool(state);
        previousSlot = HvhUtil.selectedSlot();
        if (tool != -1) HvhUtil.select(tool);

        pos = target.toImmutable();
        side = faceTowardsPlayer(pos);
        progress = 0f;
        if (rotate) HvhUtil.lookAt(Vec3d.ofCenter(pos));
        send(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK);
        mc.player.swingHand(Hand.MAIN_HAND);
        progress += state.calcBlockBreakingDelta(mc.player, mc.world, pos);
    }

    boolean tick(double range, float breakAt, boolean rotate, boolean switchBack) {
        if (pos == null) return false;
        BlockState state = mc.world.getBlockState(pos);
        if (state.isAir() || state.isReplaceable() || !HvhUtil.inReach(pos, range)) {
            finish(switchBack);
            return false;
        }

        int tool = bestTool(state);
        if (tool != -1 && tool != HvhUtil.selectedSlot()) HvhUtil.select(tool);

        if (progress < breakAt) progress += state.calcBlockBreakingDelta(mc.player, mc.world, pos);
        if (progress < breakAt) return false;

        if (rotate) HvhUtil.lookAt(Vec3d.ofCenter(pos));
        send(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK);
        mc.player.swingHand(Hand.MAIN_HAND);
        finish(switchBack);
        return true;
    }

    void abort() {
        if (pos == null) return;
        if (mc.getNetworkHandler() != null && mc.world != null && mc.player != null) send(PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK);
        pos = null;
        previousSlot = -1;
    }

    void reset() {
        pos = null;
        previousSlot = -1;
    }

    private void finish(boolean switchBack) {
        if (switchBack && previousSlot != -1 && previousSlot != HvhUtil.selectedSlot()) HvhUtil.select(previousSlot);
        pos = null;
        previousSlot = -1;
    }

    private void send(PlayerActionC2SPacket.Action action) {
        BlockPos at = pos;
        Direction face = side;
        mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(HvhUtil.selectedSlot()));
        mc.interactionManager.sendSequencedPacket(mc.world, sequence -> new PlayerActionC2SPacket(action, at, face, sequence));
    }

    static Direction faceTowardsPlayer(BlockPos pos) {
        return Direction.getFacing(mc.player.getEyePos().subtract(Vec3d.ofCenter(pos)));
    }

    static int bestTool(BlockState state) {
        int best = -1;
        float bestSpeed = 1f;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (stack.isEmpty()) continue;
            float speed = stack.getMiningSpeedMultiplier(state);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                best = slot;
            }
        }
        return best;
    }
}
