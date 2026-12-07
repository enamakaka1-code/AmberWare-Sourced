package amberware.modules.impl.hvh;

import amberware.util.inventory.InventoryUtils;
import amberware.util.repository.friend.FriendUtils;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.LinkedHashSet;
import java.util.Set;

final class HvhUtil {
    private static final MinecraftClient mc = MinecraftClient.getInstance();

    private HvhUtil() {
    }

    static PlayerEntity nearestEnemy(double range) {
        PlayerEntity best = null;
        double bestDist = range * range;
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator() || p.isCreative() || FriendUtils.isFriend(p)) continue;
            double d = mc.player.squaredDistanceTo(p);
            if (d <= bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    static int findHotbar(Item... items) {
        for (Item item : items) {
            for (int slot = 0; slot < 9; slot++) {
                if (mc.player.getInventory().getStack(slot).isOf(item)) return slot;
            }
        }
        return -1;
    }

    static Set<BlockPos> feetBlocks(Entity entity) {
        Box box = entity.getBoundingBox();
        int y = MathHelper.floor(box.minY + 0.2);
        Set<BlockPos> out = new LinkedHashSet<>();
        for (int x = MathHelper.floor(box.minX); x <= MathHelper.floor(box.maxX - 1.0E-4); x++) {
            for (int z = MathHelper.floor(box.minZ); z <= MathHelper.floor(box.maxZ - 1.0E-4); z++) {
                out.add(new BlockPos(x, y, z));
            }
        }
        return out;
    }

    static Set<BlockPos> ringAround(Set<BlockPos> inner) {
        Set<BlockPos> ring = new LinkedHashSet<>();
        for (BlockPos pos : inner) {
            for (Direction d : Direction.Type.HORIZONTAL) {
                BlockPos side = pos.offset(d);
                if (!inner.contains(side)) ring.add(side);
            }
        }
        return ring;
    }

    static boolean inReach(BlockPos pos, double range) {
        return mc.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos)) <= range * range;
    }

    static boolean canPlace(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return state.isReplaceable() && mc.world.canPlace(Blocks.OBSIDIAN.getDefaultState(), pos, ShapeContext.absent());
    }

    static Direction placeSide(BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockState neighbour = mc.world.getBlockState(pos.offset(d));
            if (neighbour.isReplaceable() || neighbour.getBlock() instanceof BlockWithEntity) continue;
            return d;
        }
        return null;
    }

    static boolean place(BlockPos pos, Hand hand, boolean rotate) {
        Direction side = placeSide(pos);
        if (side == null) return false;
        BlockPos neighbour = pos.offset(side);
        Vec3d hit = Vec3d.ofCenter(neighbour).add(Vec3d.of(side.getOpposite().getVector()).multiply(0.5));
        if (rotate) lookAt(hit);
        boolean accepted = mc.interactionManager.interactBlock(mc.player, hand,
                new BlockHitResult(hit, side.getOpposite(), neighbour, false)).isAccepted();
        if (accepted) mc.player.swingHand(hand);
        return accepted;
    }

    static void breakCrystals(Box box, boolean rotate) {
        for (EndCrystalEntity crystal : mc.world.getEntitiesByClass(EndCrystalEntity.class, box, Entity::isAlive)) {
            if (rotate) lookAt(crystal.getBoundingBox().getCenter());
            mc.interactionManager.attackEntity(mc.player, crystal);
            mc.player.swingHand(Hand.MAIN_HAND);
        }
    }

    static void select(int slot) {
        InventoryUtils.selectSlot(slot);
    }

    static int selectedSlot() {
        return mc.player.getInventory().getSelectedSlot();
    }

    static void lookAt(Vec3d point) {
        Vec3d diff = point.subtract(mc.player.getEyePos());
        double flat = Math.sqrt(diff.x * diff.x + diff.z * diff.z);
        float yaw = (float) Math.toDegrees(Math.atan2(diff.z, diff.x)) - 90f;
        float pitch = (float) -Math.toDegrees(Math.atan2(diff.y, flat));
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                MathHelper.wrapDegrees(yaw), MathHelper.clamp(pitch, -90f, 90f),
                mc.player.isOnGround(), mc.player.horizontalCollision));
    }
}
