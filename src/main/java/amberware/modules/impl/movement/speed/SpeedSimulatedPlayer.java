package amberware.modules.impl.movement.speed;

import amberware.lb.DirectionalInput;
import amberware.lb.LbModules;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.PowderSnowBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;

import java.util.List;

public final class SpeedSimulatedPlayer {
    private static final double STEP_HEIGHT = 0.5;

    public static final class Input {
        public DirectionalInput directionalInput;
        public boolean jumping;
        public boolean sprinting;
        public boolean sneaking;
        public boolean ignoreClippingAtLedge;
        public boolean forceSafeWalk;
        float movementForward;
        float movementSideways;

        public Input(DirectionalInput directionalInput, boolean jumping, boolean sprinting, boolean sneaking) {
            this.directionalInput = directionalInput;
            this.jumping = jumping;
            this.sprinting = sprinting;
            this.sneaking = sneaking;
        }

        public static Input fromClientPlayer(DirectionalInput directionalInput) {
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            Input input = new Input(directionalInput, player.input.playerInput.jump(), player.isSprinting(), player.isSneaking());
            if (LbModules.isOn("SafeWalk")) input.forceSafeWalk = true;
            return input;
        }

        void update() {
            DirectionalInput d = directionalInput;
            movementForward = d.forwards() != d.backwards() ? (d.forwards() ? 1f : -1f) : 0f;
            movementSideways = d.left() == d.right() ? 0f : (d.left() ? 1f : -1f);
            if (sneaking) {
                movementSideways = (float) (movementSideways * 0.3);
                movementForward = (float) (movementForward * 0.3);
            }
        }
    }

    private final ClientPlayerEntity player;
    public Input input;
    public Vec3d pos;
    public Vec3d velocity;
    public Box boundingBox;
    public float yaw;
    public float pitch;
    public boolean sprinting;
    public double fallDistance;
    private int jumpTriggerTime;
    private boolean jumping;
    public boolean onGround;
    public boolean horizontalCollision;
    public boolean verticalCollision;
    public boolean clipLedged;
    private int simulatedTicks;

    private SpeedSimulatedPlayer(ClientPlayerEntity player, Input input) {
        this.player = player;
        this.input = input;
        this.pos = player.getEntityPos();
        this.velocity = player.getVelocity();
        this.boundingBox = player.getBoundingBox();
        this.yaw = player.getYaw();
        this.pitch = player.getPitch();
        this.sprinting = player.isSprinting();
        this.fallDistance = player.fallDistance;
        this.jumpTriggerTime = 0;
        this.jumping = input.jumping;
        this.onGround = player.isOnGround();
        this.horizontalCollision = player.horizontalCollision;
        this.verticalCollision = player.verticalCollision;
    }

    public static SpeedSimulatedPlayer fromClientPlayer(Input input) {
        return new SpeedSimulatedPlayer(MinecraftClient.getInstance().player, input);
    }

    private World world() {
        return player.getEntityWorld();
    }

    public void tick() {
        clipLedged = false;
        if (pos.y <= -70) return;

        input.update();

        if (jumpTriggerTime > 0) jumpTriggerTime--;
        jumping = input.jumping;

        double motionX = Math.abs(velocity.x) < 0.003 ? 0.0 : velocity.x;
        double motionY = Math.abs(velocity.y) < 0.003 ? 0.0 : velocity.y;
        double motionZ = Math.abs(velocity.z) < 0.003 ? 0.0 : velocity.z;
        velocity = new Vec3d(motionX, motionY, motionZ);

        if (jumping && onGround && jumpTriggerTime == 0) {
            jump();
            jumpTriggerTime = 10;
        }

        Vec3d movementInput = new Vec3d(input.movementSideways * 0.98, 0.0, input.movementForward * 0.98);

        if (hasStatusEffect(StatusEffects.SLOW_FALLING) || hasStatusEffect(StatusEffects.LEVITATION)) fallDistance = 0.0;

        travel(movementInput);
        simulatedTicks++;
    }

    private void travel(Vec3d movementInput) {
        double beforeTravelVelocityY = velocity.y;
        double gravity = 0.08;
        if (velocity.y <= 0.0 && hasStatusEffect(StatusEffects.SLOW_FALLING)) {
            gravity = 0.01;
            fallDistance = 0.0;
        }

        BlockPos blockPos = BlockPos.ofFloored(pos.x, boundingBox.minY - 0.5000001, pos.z);
        float slipperiness = world().getBlockState(blockPos).getBlock().getSlipperiness();
        float friction = onGround ? slipperiness * 0.91f : 0.91f;
        Vec3d movement = applyMovementInput(movementInput, slipperiness);
        double verticalMovement = movement.y;
        StatusEffectInstance levitation = getStatusEffect(StatusEffects.LEVITATION);
        if (levitation != null) {
            verticalMovement += (0.05 * (levitation.getAmplifier() + 1) - movement.y) * 0.2;
        } else if (!world().isChunkLoaded(blockPos)) {
            verticalMovement = pos.y > world().getBottomY() ? -0.1 : 0.0;
        } else if (!player.hasNoGravity()) {
            verticalMovement -= gravity;
        }

        if (player.hasNoDrag()) {
            velocity = new Vec3d(movement.x, verticalMovement, movement.z);
        } else {
            velocity = new Vec3d(movement.x * friction, verticalMovement * 0.9800000190734863, movement.z * friction);
        }

        if (player.getAbilities().flying && !player.hasVehicle()) {
            velocity = new Vec3d(velocity.x, beforeTravelVelocityY * 0.6, velocity.z);
            fallDistance = 0.0;
        }
    }

    private Vec3d applyMovementInput(Vec3d movementInput, float slipperiness) {
        float speed = onGround ? 0.1f * (0.21600002f / (slipperiness * slipperiness * slipperiness))
                : (input.sprinting ? (float) (0.02f + 0.005999999865889549) : 0.02f);
        velocity = velocity.add(movementInputToVelocity(movementInput, speed, yaw));
        velocity = handleOnClimbable(velocity);
        velocity = applyWebSpeed(velocity);
        move(velocity);

        Vec3d vec = velocity;
        if ((horizontalCollision || jumping) && (isClimbing()
                || world().getBlockState(BlockPos.ofFloored(pos)).isOf(Blocks.POWDER_SNOW) && PowderSnowBlock.canWalkOnPowderSnow(player))) {
            vec = new Vec3d(vec.x, 0.2, vec.z);
        }
        return vec;
    }

    public static Vec3d movementInputToVelocity(Vec3d movementInput, float speed, float yaw) {
        double d = movementInput.lengthSquared();
        if (d < 1.0E-7) return Vec3d.ZERO;
        Vec3d vec = (d > 1.0 ? movementInput.normalize() : movementInput).multiply(speed);
        float sin = MathHelper.sin(yaw * (float) (Math.PI / 180.0));
        float cos = MathHelper.cos(yaw * (float) (Math.PI / 180.0));
        return new Vec3d(vec.x * cos - vec.z * sin, vec.y, vec.z * cos + vec.x * sin);
    }

    private void move(Vec3d movement) {
        Vec3d backedOffMovement = maybeBackOffFromEdge(movement);
        Vec3d adjustedMovement = adjustMovementForCollisions(backedOffMovement);

        if (adjustedMovement.lengthSquared() > 1.0E-7) {
            pos = pos.add(adjustedMovement);
            boundingBox = player.getDimensions(player.getPose()).getBoxAt(pos);
        }

        boolean xCollision = !MathHelper.approximatelyEquals(backedOffMovement.x, adjustedMovement.x);
        boolean zCollision = !MathHelper.approximatelyEquals(backedOffMovement.z, adjustedMovement.z);

        horizontalCollision = xCollision || zCollision;
        verticalCollision = backedOffMovement.y != adjustedMovement.y;
        onGround = verticalCollision && backedOffMovement.y < 0.0;

        if (onGround) {
            fallDistance = 0.0;
        } else if (backedOffMovement.y < 0) {
            fallDistance -= backedOffMovement.y;
        }

        if (horizontalCollision || verticalCollision) {
            velocity = new Vec3d(xCollision ? 0.0 : velocity.x, onGround ? 0.0 : velocity.y, zCollision ? 0.0 : velocity.z);
        }
    }

    private Vec3d adjustMovementForCollisions(Vec3d movement) {
        Box collisionBox = new Box(-0.3, 0.0, -0.3, 0.3, 1.8, 0.3).offset(pos);
        List<VoxelShape> entityCollisions = List.of();
        World world = world();

        Vec3d adjustedMovement = movement.lengthSquared() == 0.0 ? movement
                : Entity.adjustMovementForCollisions(player, movement, collisionBox, world, entityCollisions);
        boolean collidedX = movement.x != adjustedMovement.x;
        boolean collidedY = movement.y != adjustedMovement.y;
        boolean collidedZ = movement.z != adjustedMovement.z;
        boolean onGroundOrFalling = onGround || collidedY && movement.y < 0.0;
        float stepHeight = player.getStepHeight();

        if (stepHeight > 0.0f && onGroundOrFalling && (collidedX || collidedZ)) {
            Vec3d steppedMovement = Entity.adjustMovementForCollisions(player, new Vec3d(movement.x, stepHeight, movement.z),
                    collisionBox, world, entityCollisions);
            Vec3d stepUpMovement = Entity.adjustMovementForCollisions(player, new Vec3d(0.0, stepHeight, 0.0),
                    collisionBox.stretch(movement.x, 0.0, movement.z), world, entityCollisions);
            Vec3d stepDownMovement = Entity.adjustMovementForCollisions(player, new Vec3d(movement.x, 0.0, movement.z),
                    collisionBox.offset(stepUpMovement), world, entityCollisions).add(stepUpMovement);

            if (stepUpMovement.y < stepHeight && stepDownMovement.horizontalLengthSquared() > steppedMovement.horizontalLengthSquared()) {
                steppedMovement = stepDownMovement;
            }

            if (steppedMovement.horizontalLengthSquared() > adjustedMovement.horizontalLengthSquared()) {
                return steppedMovement.add(Entity.adjustMovementForCollisions(player, new Vec3d(0.0, -steppedMovement.y + movement.y, 0.0),
                        collisionBox.offset(steppedMovement), world, entityCollisions));
            }
        }
        return adjustedMovement;
    }

    public void jump() {
        double jumpPower = getJumpPower();
        velocity = new Vec3d(velocity.x, Math.max(jumpPower, velocity.y), velocity.z);
        if (sprinting) {
            float yawRadians = yaw * (float) (Math.PI / 180.0);
            velocity = velocity.add(-MathHelper.sin(yawRadians) * 0.2f, 0.0, MathHelper.cos(yawRadians) * 0.2f);
        }
    }

    private Vec3d handleOnClimbable(Vec3d motion) {
        if (!isClimbing()) return motion;
        fallDistance = 0.0;
        double clampedX = MathHelper.clamp(motion.x, -0.15000000596046448, 0.15000000596046448);
        double clampedZ = MathHelper.clamp(motion.z, -0.15000000596046448, 0.15000000596046448);
        double clampedY = Math.max(motion.y, -0.15000000596046448);
        if (clampedY < 0.0 && !world().getBlockState(BlockPos.ofFloored(pos)).isOf(Blocks.SCAFFOLDING) && player.isHoldingOntoLadder()) {
            clampedY = 0.0;
        }
        return new Vec3d(clampedX, clampedY, clampedZ);
    }

    private Vec3d applyWebSpeed(Vec3d motion) {
        if (!world().getBlockState(BlockPos.ofFloored(pos)).isOf(Blocks.COBWEB)) return motion;
        return hasStatusEffect(StatusEffects.WEAVING) ? motion.multiply(0.5, 0.25, 0.5) : motion.multiply(0.25, 0.05, 0.25);
    }

    private boolean isClimbing() {
        BlockPos blockPos = BlockPos.ofFloored(pos);
        BlockState state = world().getBlockState(blockPos);
        if (state.isIn(BlockTags.CLIMBABLE)) return true;
        if (state.getBlock() instanceof TrapdoorBlock && state.get(TrapdoorBlock.OPEN)) {
            BlockState below = world().getBlockState(blockPos.down());
            return below.isOf(Blocks.LADDER) && below.get(LadderBlock.FACING) == state.get(TrapdoorBlock.FACING);
        }
        return false;
    }

    private Vec3d maybeBackOffFromEdge(Vec3d movement) {
        if (!(movement.y <= 0.0) || !isAboveGround()) return movement;
        World world = world();
        double xMovement = movement.x;
        double zMovement = movement.z;
        double step = 0.05;

        while (xMovement != 0.0 && world.isSpaceEmpty(player, boundingBox.offset(xMovement, -STEP_HEIGHT, 0.0))) {
            if (xMovement < step && xMovement >= -step) xMovement = 0.0;
            else if (xMovement > 0.0) xMovement -= step;
            else xMovement += step;
        }
        while (zMovement != 0.0 && world.isSpaceEmpty(player, boundingBox.offset(0.0, -STEP_HEIGHT, zMovement))) {
            if (zMovement < step && zMovement >= -step) zMovement = 0.0;
            else if (zMovement > 0.0) zMovement -= step;
            else zMovement += step;
        }
        while (xMovement != 0.0 && zMovement != 0.0 && world.isSpaceEmpty(player, boundingBox.offset(xMovement, -STEP_HEIGHT, zMovement))) {
            if (xMovement < step && xMovement >= -step) xMovement = 0.0;
            else if (xMovement > 0.0) xMovement -= step;
            else xMovement += step;

            if (zMovement < step && zMovement >= -step) zMovement = 0.0;
            else if (zMovement > 0.0) zMovement -= step;
            else zMovement += step;
        }

        if (movement.x != xMovement || movement.z != zMovement) clipLedged = true;
        if (shouldClipAtLedge()) return new Vec3d(xMovement, movement.y, zMovement);
        return movement;
    }

    private boolean shouldClipAtLedge() {
        return !input.ignoreClippingAtLedge && (input.sneaking || input.forceSafeWalk);
    }

    private boolean isAboveGround() {
        return onGround || fallDistance < STEP_HEIGHT
                && !world().isSpaceEmpty(player, boundingBox.offset(0.0, fallDistance - STEP_HEIGHT, 0.0));
    }

    private float getJumpPower() {
        float f = world().getBlockState(BlockPos.ofFloored(pos)).getBlock().getJumpVelocityMultiplier();
        float g = world().getBlockState(BlockPos.ofFloored(pos.x, boundingBox.minY - 0.5000001, pos.z)).getBlock().getJumpVelocityMultiplier();
        float multiplier = f == 1.0 ? g : f;
        StatusEffectInstance jumpBoost = getStatusEffect(StatusEffects.JUMP_BOOST);
        float boost = jumpBoost != null ? 0.1f * (jumpBoost.getAmplifier() + 1f) : 0f;
        return (float) player.getAttributeValue(EntityAttributes.JUMP_STRENGTH) * multiplier + boost;
    }

    private boolean hasStatusEffect(RegistryEntry<StatusEffect> effect) {
        return getStatusEffect(effect) != null;
    }

    private StatusEffectInstance getStatusEffect(RegistryEntry<StatusEffect> effect) {
        StatusEffectInstance instance = player.getStatusEffect(effect);
        if (instance == null) return null;
        if (!instance.isInfinite() && instance.getDuration() < simulatedTicks) return null;
        return instance;
    }
}
