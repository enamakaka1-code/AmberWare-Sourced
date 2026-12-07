package amberware.modules.impl.movement.fly;

import amberware.Initialization;
import amberware.lb.DirectionalInput;
import amberware.lb.LbMove;
import amberware.lb.LbSequence;
import amberware.mixin.lb.fly.LbFlyMovePacketAccessor;
import amberware.modules.module.ModuleRepository;
import amberware.modules.module.ModuleStructure;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

public final class FlyUtil {
    private FlyUtil() {
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    public static void setVelocityY(double y) {
        ClientPlayerEntity player = mc().player;
        Vec3d velocity = player.getVelocity();
        player.setVelocity(velocity.x, y, velocity.z);
    }

    public static int tickUntil(LbSequence s, BooleanSupplier condition) {
        int ticks = 0;
        do {
            s.waitTicks(1);
            ticks++;
        } while (!condition.getAsBoolean());
        return ticks;
    }

    public static float random(float min, float max) {
        if (max <= min) return min;
        return (float) ThreadLocalRandom.current().nextDouble(min, max);
    }

    public static int random(int min, int max) {
        if (max <= min) return min;
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    public static void setY(PlayerMoveC2SPacket packet, double y) {
        ((LbFlyMovePacketAccessor) packet).amberware$flySetY(y);
    }

    public static double getRawY(PlayerMoveC2SPacket packet) {
        return ((LbFlyMovePacketAccessor) packet).amberware$flyGetY();
    }

    public static void setOnGround(PlayerMoveC2SPacket packet, boolean onGround) {
        ((LbFlyMovePacketAccessor) packet).amberware$flySetOnGround(onGround);
    }

    public static void setModuleState(String name, boolean state) {
        Initialization instance = Initialization.getInstance();
        if (instance == null || instance.getManager() == null) return;
        ModuleRepository repository = instance.getManager().getModuleRepository();
        if (repository == null) return;
        for (ModuleStructure module : repository.modules()) {
            if (module.getName().equalsIgnoreCase(name) && module.isState() != state) module.setState(state);
        }
    }

    public static boolean collides(Box box) {
        for (VoxelShape shape : mc().world.getBlockCollisions(mc().player, box)) {
            if (!shape.isEmpty()) return true;
        }
        return false;
    }

    public static boolean isCloseToEdge(DirectionalInput input, double distance) {
        ClientPlayerEntity player = mc().player;
        Vec3d pos = player.getEntityPos();

        float slipperiness = mc().world.getBlockState(player.getVelocityAffectingPos()).getBlock().getSlipperiness();
        if (!player.isOnGround()) slipperiness = 1f;
        Vec3d velocity = player.getVelocity();
        Vec3d moved = new Vec3d(velocity.x, 0.0, velocity.z);
        if (input.isMoving()) {
            double acceleration = player.isOnGround()
                    ? player.getMovementSpeed() * (0.21600002f / (slipperiness * slipperiness * slipperiness))
                    : 0.02;
            double yaw = Math.toRadians(LbMove.movementDirection(input));
            moved = moved.add(-Math.sin(yaw) * acceleration, 0.0, Math.cos(yaw) * acceleration);
        }
        Vec3d simulatedPos = pos.add(moved);
        Vec3d nextVelocity = moved.multiply(slipperiness * 0.91f);

        Vec3d direction;
        if (nextVelocity.horizontalLengthSquared() > 0.003 * 0.003) {
            direction = new Vec3d(nextVelocity.x, 0.0, nextVelocity.z).normalize();
        } else {
            direction = Vec3d.fromPolar(0f, LbMove.movementDirection(input));
        }

        Vec3d from = pos.add(0.0, -0.1, 0.0);
        Vec3d to = from.add(direction.multiply(distance));
        if (findEdgeCollision(from, to, 0.5f) != null) return true;

        Vec3d posInTwoTicks = simulatedPos.add(nextVelocity.x, 0.0, nextVelocity.z);
        return wouldBeCloseToFallOff(pos) || wouldBeCloseToFallOff(posInTwoTicks);
    }

    public static boolean wouldBeCloseToFallOff(Vec3d position) {
        ClientPlayerEntity player = mc().player;
        EntityDimensions dimensions = player.getDimensions(player.getPose());
        Box hitbox = dimensions.getBoxAt(position)
                .expand(-0.05, 0.0, -0.05)
                .offset(0.0, player.fallDistance - player.getStepHeight(), 0.0);
        return mc().world.isSpaceEmpty(player, hitbox);
    }

    public static Vec3d findEdgeCollision(Vec3d from, Vec3d to, float allowedDropDown) {
        Vec3d line = to.subtract(from);
        if (line.lengthSquared() <= 1.0E-12) return null;

        List<Box> boxes = collectCollisionBoxes(from, to, allowedDropDown);
        Vec3d currentFrom = from;
        Vec3d extendedFrom = from.add(line.multiply(-1000.0));
        Vec3d extendedTo = to.add(line.multiply(1000.0));

        while (true) {
            List<Box> containing = new ArrayList<>();
            for (Box box : boxes) if (box.contains(currentFrom)) containing.add(box);
            if (containing.isEmpty()) return currentFrom;
            for (Box box : containing) if (box.contains(to)) return null;

            Vec3d best = null;
            double bestDistance = Double.MAX_VALUE;
            for (Box box : containing) {
                Vec3d hit = box.raycast(extendedTo, extendedFrom).orElse(null);
                if (hit == null) continue;
                double d = hit.squaredDistanceTo(to);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = hit;
                }
            }
            if (best == null) return null;
            currentFrom = best;
            boxes.removeAll(containing);
        }
    }

    private static List<Box> collectCollisionBoxes(Vec3d from, Vec3d to, float allowedDropDown) {
        MinecraftClient mc = mc();
        EntityDimensions dims = mc.player.getDimensions(EntityPose.STANDING);
        Box union = dims.getBoxAt(from).union(dims.getBoxAt(to));

        BlockPos fromPos = BlockPos.ofFloored(union.minX - 0.3 - 1.0E-7, union.minY - allowedDropDown - 1.0E-7, union.minZ - 0.3 - 1.0E-7);
        BlockPos toPos = BlockPos.ofFloored(union.maxX + 0.3 + 1.0E-7, union.minY + 1.0E-7, union.maxZ + 0.3 + 1.0E-7);

        Vec3d line = to.subtract(from);
        Vec3d extendedFrom = from.add(line.multiply(-1000.0));
        Vec3d extendedTo = to.add(line.multiply(1000.0));

        List<Box> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.iterate(fromPos, toPos)) {
            BlockState state = mc.world.getBlockState(pos);
            VoxelShape shape = state.getCollisionShape(mc.world, pos);
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            shape.forEachBox((minX, minY, minZ, maxX, maxY, maxZ) -> {
                Box adjusted = new Box(minX - 0.3, minY - 1.0, minZ - 0.3, maxX + 0.3, maxY + allowedDropDown + 0.05, maxZ + 0.3)
                        .offset(x, y, z);
                if (adjusted.raycast(extendedFrom, extendedTo).isEmpty()) return;
                found.add(adjusted);
            });
        }
        return found;
    }

    public static float wrapDegrees(float degrees) {
        return MathHelper.wrapDegrees(degrees);
    }
}
