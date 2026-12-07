package amberware.modules.impl.combat.pvpbot;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.DamageUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.RaycastContext;

final class CrystalPlanner {
    record Plan(BlockPos base, Vec3d aimPoint, float targetDamage, float selfDamage) {
    }

    private final MinecraftClient mc = MinecraftClient.getInstance();

    Plan bestPlace(PlayerEntity target, Vec3d predicted, float minDamage, float maxSelf) {
        Vec3d eyes = mc.player.getEyePos();
        double reach = mc.player.getBlockInteractionRange() - 0.2;
        Vec3d offset = predicted.subtract(target.getEntityPos());
        BlockPos feet = BlockPos.ofFloored(predicted);
        float targetHealth = target.getHealth() + target.getAbsorptionAmount();
        Plan best = null;
        double bestScore = Double.NEGATIVE_INFINITY;

        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -2; dy <= 0; dy++) {
                    BlockPos base = feet.add(dx, dy, dz);
                    BlockState state = mc.world.getBlockState(base);
                    if (!state.isOf(Blocks.OBSIDIAN) && !state.isOf(Blocks.BEDROCK)) continue;
                    BlockPos above = base.up();
                    if (!mc.world.isAir(above)) continue;
                    Box space = new Box(above.getX(), above.getY(), above.getZ(), above.getX() + 1.0, above.getY() + 2.0, above.getZ() + 1.0);
                    if (!mc.world.getOtherEntities(null, space).isEmpty()) continue;

                    Vec3d aim = new Vec3d(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
                    if (eyes.distanceTo(aim) > reach || !canSeeTop(eyes, base, aim)) continue;

                    Vec3d blast = aim;
                    float targetDamage = damage(target, blast, offset);
                    float selfDamage = damage(mc.player, blast, Vec3d.ZERO);
                    if (!safe(selfDamage, maxSelf)) continue;
                    if (targetDamage < minDamage && targetDamage < targetHealth) continue;

                    double score = targetDamage - selfDamage * 0.6;
                    if (score > bestScore) {
                        bestScore = score;
                        best = new Plan(base, aim, targetDamage, selfDamage);
                    }
                }
            }
        }
        return best;
    }

    EndCrystalEntity bestCrystal(PlayerEntity target, Vec3d predicted, float minDamage, float maxSelf) {
        Vec3d offset = predicted.subtract(target.getEntityPos());
        double reach = mc.player.getEntityInteractionRange();
        float targetHealth = target.getHealth() + target.getAbsorptionAmount();
        EndCrystalEntity best = null;
        float bestDamage = 0f;
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof EndCrystalEntity crystal) || !crystal.isAlive()) continue;
            if (boxDistance(mc.player.getEyePos(), crystal.getBoundingBox()) > reach) continue;
            Vec3d blast = crystal.getEntityPos();
            float targetDamage = damage(target, blast, offset);
            float selfDamage = damage(mc.player, blast, Vec3d.ZERO);
            if (!safe(selfDamage, maxSelf)) continue;
            if (targetDamage < minDamage && targetDamage < targetHealth) continue;
            if (targetDamage > bestDamage) {
                bestDamage = targetDamage;
                best = crystal;
            }
        }
        return best;
    }

    private boolean safe(float selfDamage, float maxSelf) {
        float health = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        return selfDamage <= maxSelf && selfDamage < health - 2.0f;
    }

    private boolean canSeeTop(Vec3d eyes, BlockPos base, Vec3d aim) {
        if (eyes.y <= aim.y) return false;
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eyes, aim.add(0, -0.05, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(base) && hit.getSide() == Direction.UP;
    }

    float damage(LivingEntity entity, Vec3d blast, Vec3d offset) {
        double power = 12.0;
        double distance = entity.getEntityPos().add(offset).distanceTo(blast) / power;
        if (distance > 1.0) return 0f;
        double impact = (1.0 - distance) * exposure(entity, blast, offset);
        float amount = (float) ((impact * impact + impact) / 2.0 * 7.0 * power + 1.0);

        if (entity instanceof PlayerEntity) {
            Difficulty difficulty = mc.world.getDifficulty();
            if (difficulty == Difficulty.PEACEFUL) return 0f;
            if (difficulty == Difficulty.EASY) amount = Math.min(amount / 2.0f + 1.0f, amount);
            if (difficulty == Difficulty.HARD) amount = amount * 3.0f / 2.0f;
        }
        amount = DamageUtil.getDamageLeft(entity, amount, mc.world.getDamageSources().explosion(null, null),
                entity.getArmor(), (float) entity.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS));
        StatusEffectInstance resistance = entity.getStatusEffect(StatusEffects.RESISTANCE);
        if (resistance != null) amount *= Math.max(0f, 1f - 0.2f * (resistance.getAmplifier() + 1));
        return Math.max(0f, amount);
    }

    private double exposure(LivingEntity entity, Vec3d blast, Vec3d offset) {
        Box box = entity.getBoundingBox().offset(offset);
        double[] heights = {0.1, 0.5, 0.9};
        int seen = 0;
        for (double h : heights) {
            Vec3d point = new Vec3d((box.minX + box.maxX) / 2, box.minY + (box.maxY - box.minY) * h, (box.minZ + box.maxZ) / 2);
            HitResult hit = mc.world.raycast(new RaycastContext(point, blast,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, entity));
            if (hit.getType() == HitResult.Type.MISS) seen++;
        }
        return seen / 3.0;
    }

    static double boxDistance(Vec3d point, Box box) {
        double x = Math.max(box.minX - point.x, Math.max(0, point.x - box.maxX));
        double y = Math.max(box.minY - point.y, Math.max(0, point.y - box.maxY));
        double z = Math.max(box.minZ - point.z, Math.max(0, point.z - box.maxZ));
        return Math.sqrt(x * x + y * y + z * z);
    }
}
