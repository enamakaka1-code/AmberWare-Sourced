package amberware.modules.impl.movement.speed;

import amberware.Initialization;
import amberware.lb.LbModules;
import amberware.modules.module.ModuleRepository;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.setting.Setting;
import amberware.modules.module.setting.implement.SelectSetting;
import net.minecraft.block.CobwebBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.List;

public final class SpeedUtil {
    private SpeedUtil() {
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    public static ModuleStructure module(String name) {
        Initialization instance = Initialization.getInstance();
        if (instance == null || instance.getManager() == null) return null;
        ModuleRepository repository = instance.getManager().getModuleRepository();
        if (repository == null) return null;
        for (ModuleStructure module : repository.modules()) if (module.getName().equalsIgnoreCase(name)) return module;
        return null;
    }

    public static void onGameThread(Runnable runnable) {
        MinecraftClient mc = mc();
        if (mc.isOnThread()) runnable.run();
        else mc.execute(runnable);
    }

    public static int speedAmplifier() {
        StatusEffectInstance effect = mc().player.getStatusEffect(StatusEffects.SPEED);
        return effect == null ? 0 : effect.getAmplifier();
    }

    public static Vec3d multiplyXZ(Vec3d vec, double factor) {
        return new Vec3d(vec.x * factor, vec.y, vec.z * factor);
    }

    public static void setVelocityY(double y) {
        ClientPlayerEntity player = mc().player;
        Vec3d v = player.getVelocity();
        player.setVelocity(v.x, y, v.z);
    }

    public static void addVelocityY(double y) {
        ClientPlayerEntity player = mc().player;
        Vec3d v = player.getVelocity();
        player.setVelocity(v.x, v.y + y, v.z);
    }

    public static boolean anyBlockCollision(Box box) {
        for (VoxelShape shape : mc().world.getBlockCollisions(mc().player, box)) {
            if (!shape.isEmpty()) return true;
        }
        return false;
    }

    public static boolean isMovementYFallDamage(EntityVelocityUpdateS2CPacket packet) {
        long bits = Double.doubleToRawLongBits(packet.getVelocity().y);
        return bits == -4633060179779189496L || bits == -4633068976409115392L;
    }

    public static float jumpPower(PlayerEntity player) {
        var world = player.getEntityWorld();
        float f = world.getBlockState(player.getBlockPos()).getBlock().getJumpVelocityMultiplier();
        float g = world.getBlockState(player.getVelocityAffectingPos()).getBlock().getJumpVelocityMultiplier();
        float multiplier = f == 1.0 ? g : f;
        return (float) player.getAttributeValue(EntityAttributes.JUMP_STRENGTH) * multiplier + player.getJumpBoostVelocityModifier();
    }

    public static double attackSpeed(ItemStack stack) {
        double base = mc().player.getAttributeBaseValue(EntityAttributes.ATTACK_SPEED);
        double[] add = {0.0}, multiplyBase = {0.0}, multiplyTotal = {1.0};
        AttributeModifiersComponent modifiers = stack.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.DEFAULT);
        modifiers.applyModifiers(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (!attribute.equals(EntityAttributes.ATTACK_SPEED)) return;
            if (modifier.operation() == EntityAttributeModifier.Operation.ADD_VALUE) add[0] += modifier.value();
            else if (modifier.operation() == EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE) multiplyBase[0] += modifier.value();
            else multiplyTotal[0] *= 1.0 + modifier.value();
        });
        double value = base + add[0];
        value += value * multiplyBase[0];
        return value * multiplyTotal[0];
    }

    public static boolean criticalsJumpRunning() {
        ModuleStructure criticals = module("Criticals");
        if (criticals == null || !criticals.isState()) return false;
        Setting mode = criticals.get("Mode");
        return mode instanceof SelectSetting select && select.isSelected("Jump");
    }

    public static boolean allowsCriticalHit(boolean ignoreOnGround) {
        ClientPlayerEntity player = mc().player;
        if (LbModules.isOn("Fly")) return false;
        if (player.isTouchingWater() || player.isInLava() || player.hasVehicle()) return false;
        if (inCobweb(player.getBoundingBox())) return false;
        if (player.hasStatusEffect(StatusEffects.LEVITATION) || player.hasStatusEffect(StatusEffects.BLINDNESS)
                || player.hasStatusEffect(StatusEffects.SLOW_FALLING)) return false;
        if (player.isClimbing() || player.hasNoGravity() || player.isRiding() || player.getAbilities().flying) return false;
        return !(player.isOnGround() && !ignoreOnGround);
    }

    private static boolean inCobweb(Box box) {
        var world = mc().world;
        int minX = MathHelper.floor(box.minX), minY = MathHelper.floor(box.minY), minZ = MathHelper.floor(box.minZ);
        int maxX = MathHelper.floor(box.maxX), maxY = MathHelper.floor(box.maxY), maxZ = MathHelper.floor(box.maxZ);
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (world.getBlockState(pos.set(x, y, z)).getBlock() instanceof CobwebBlock) return true;
                }
            }
        }
        return false;
    }

    private static float ticksUntilNextCrit() {
        ClientPlayerEntity player = mc().player;
        float perTick = player.getAttackCooldownProgressPerTick();
        float durationToWait = perTick * 0.9f - 0.5f;
        float waited = player.getAttackCooldownProgress(0f) * perTick;
        return Math.max(0f, durationToWait - waited);
    }

    public static boolean criticalsShouldWaitForJump(float initialMotion) {
        if (!allowsCriticalHit(true) || !criticalsJumpRunning()) return false;
        ClientPlayerEntity player = mc().player;

        float ticksTillFall = initialMotion / 0.08f;
        float nextPossibleCrit = ticksUntilNextCrit();

        Vec3d v = player.getVelocity();
        int landing = findLandingTick(player.getX(), player.getY(), player.getZ(), v.x, v.y + initialMotion, v.z,
                player.getYaw(), (int) (ticksTillFall * 3f));
        int ticksTillNextOnGround = landing >= 0 ? landing : (int) ticksTillFall * 2;

        if (ticksTillNextOnGround + ticksTillFall < nextPossibleCrit) return false;
        return ticksTillFall + 1f < nextPossibleCrit;
    }

    public static int findLandingTick(double x, double y, double z, double mx, double my, double mz, float yaw, int ticks) {
        ClientPlayerEntity player = mc().player;
        var world = mc().world;
        Box box = player.getDimensions(player.getPose()).getBoxAt(x, y, z);
        Vec3d input = new Vec3d(player.input.getMovementInput().x * 0.98, 0.0, player.input.getMovementInput().y * 0.98);
        float airSpeed = player.getMovementSpeed() * 0.1f;
        double gravity = player.getFinalGravity();
        StatusEffectInstance slowFalling = player.getStatusEffect(StatusEffects.SLOW_FALLING);

        for (int i = 0; i < ticks; i++) {
            if (airSpeed > 0f) {
                Vec3d push = SpeedSimulatedPlayer.movementInputToVelocity(input, airSpeed, yaw);
                mx += push.x;
                mz += push.z;
            }
            Vec3d intended = new Vec3d(mx, my, mz);
            List<VoxelShape> entities = world.getEntityCollisions(player, box.stretch(intended));
            Vec3d resolved = intended.lengthSquared() == 0.0 ? intended
                    : net.minecraft.entity.Entity.adjustMovementForCollisions(player, intended, box, world, entities);
            boolean collidedDownwards = intended.y < 0.0 && resolved.y != intended.y;
            box = box.offset(resolved);
            if (collidedDownwards) return i;

            if (resolved.x != intended.x) mx = 0.0;
            if (resolved.y != intended.y) my = 0.0;
            if (resolved.z != intended.z) mz = 0.0;

            boolean slow = my <= 0.0 && slowFalling != null && (slowFalling.isInfinite() || slowFalling.getDuration() >= i);
            my -= slow ? Math.min(gravity, 0.01) : gravity;
            mx *= 0.91f;
            my *= 0.98f;
            mz *= 0.91f;
        }
        return -1;
    }
}
