package amberware.modules.impl.combat.criticals;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.List;

public class FallingPlayer {
    private final ClientPlayerEntity player;
    public double x;
    public double y;
    public double z;
    private double motionX;
    private double motionY;
    private double motionZ;
    private final float yaw;

    private int simulatedTicks = 0;
    private Box boundingBox;

    public FallingPlayer(ClientPlayerEntity player, double x, double y, double z,
                         double motionX, double motionY, double motionZ, float yaw) {
        this.player = player;
        this.x = x;
        this.y = y;
        this.z = z;
        this.motionX = motionX;
        this.motionY = motionY;
        this.motionZ = motionZ;
        this.yaw = yaw;
        this.boundingBox = player.getDimensions(player.getPose()).getBoxAt(x, y, z);
    }

    public static FallingPlayer fromPlayer(ClientPlayerEntity player) {
        Vec3d velocity = player.getVelocity();
        return new FallingPlayer(player, player.getX(), player.getY(), player.getZ(),
                velocity.x, velocity.y, velocity.z, player.getYaw());
    }

    public Integer findCollision(int ticks) {
        Vec3d rotationVec = player.getRotationVector();

        for (int i = 0; i < ticks; i++) {
            if (advanceSimulation(rotationVec)) {
                return i;
            }
        }
        return null;
    }

    private Vec3d calculateMovementForTick(Vec3d rotationVec) {
        if (player.isGliding()) {
            calculateElytraTick(rotationVec);
        } else {
            applyAirInput();
        }
        return new Vec3d(motionX, motionY, motionZ);
    }

    private void applyAirInput() {
        float speed = player.isSprinting() ? 0.025999999f : 0.02f;
        Vec2f input = player.input.getMovementInput();
        Vec3d inputVec = Entity.movementInputToVelocity(new Vec3d(input.x * 0.98, 0.0, input.y * 0.98), speed, yaw);
        motionX += inputVec.x;
        motionZ += inputVec.z;
    }

    private void applyFreeFallForces() {
        motionY -= effectiveGravity();
        motionX *= 0.91f;
        motionY *= 0.98f;
        motionZ *= 0.91f;
    }

    private void calculateElytraTick(Vec3d rotationVec) {
        double pitchRad = player.getPitch() * MathHelper.RADIANS_PER_DEGREE;

        double lookHorLength = Math.sqrt(rotationVec.x * rotationVec.x + rotationVec.z * rotationVec.z);
        double moveHorLength = Math.sqrt(motionX * motionX + motionZ * motionZ);
        double gravity = effectiveGravity();

        double m = rotationVec.length();
        float n = MathHelper.cos((float) pitchRad);

        n = (float) ((double) n * (double) n * Math.min(1.0, m / 0.4));

        Vec3d vec = new Vec3d(motionX, motionY + gravity * (-1.0 + n * 0.75), motionZ);

        double q;
        if (vec.y < 0.0 && lookHorLength > 0.0) {
            q = vec.y * -0.1 * n;
            vec = vec.add(rotationVec.x * q / lookHorLength, q, rotationVec.z * q / lookHorLength);
        }

        if (pitchRad < 0.0 && lookHorLength > 0.0) {
            q = moveHorLength * -MathHelper.sin((float) pitchRad) * 0.04;
            vec = vec.add(-rotationVec.x * q / lookHorLength, q * 3.2, -rotationVec.z * q / lookHorLength);
        }

        if (lookHorLength > 0.0) {
            vec = vec.add(
                    (rotationVec.x / lookHorLength * moveHorLength - vec.x) * 0.1,
                    0.0,
                    (rotationVec.z / lookHorLength * moveHorLength - vec.z) * 0.1
            );
        }

        motionX = vec.x * 0.99f;
        motionY = vec.y * 0.98f;
        motionZ = vec.z * 0.99f;
    }

    private double effectiveGravity() {
        double rawGravity = player.getFinalGravity();
        if (motionY <= 0.0 && hasStatusEffect(StatusEffects.SLOW_FALLING)) {
            return Math.min(rawGravity, 0.01);
        }
        return rawGravity;
    }

    private boolean hasStatusEffect(RegistryEntry<StatusEffect> effect) {
        StatusEffectInstance instance = player.getStatusEffect(effect);
        return instance != null && instance.getDuration() >= simulatedTicks;
    }

    private boolean advanceSimulation(Vec3d rotationVec) {
        Vec3d intendedMovement = calculateMovementForTick(rotationVec);
        Vec3d resolvedMovement = collidePlayer(intendedMovement);
        boolean collidedDownwards = intendedMovement.y < 0.0 && resolvedMovement.y != intendedMovement.y;

        x += resolvedMovement.x;
        y += resolvedMovement.y;
        z += resolvedMovement.z;
        boundingBox = boundingBox.offset(resolvedMovement);

        if (collidedDownwards) {
            return true;
        }

        motionX = resolvedMovement.x != intendedMovement.x ? 0.0 : motionX;
        motionY = resolvedMovement.y != intendedMovement.y ? 0.0 : motionY;
        motionZ = resolvedMovement.z != intendedMovement.z ? 0.0 : motionZ;

        if (!player.isGliding()) {
            applyFreeFallForces();
        }

        simulatedTicks++;
        return false;
    }

    private Vec3d collidePlayer(Vec3d movement) {
        if (movement.lengthSquared() == 0.0) {
            return movement;
        }
        List<VoxelShape> entityColliders = player.getEntityWorld().getEntityCollisions(player, boundingBox.stretch(movement));
        return Entity.adjustMovementForCollisions(player, movement, boundingBox, player.getEntityWorld(), entityColliders);
    }
}
