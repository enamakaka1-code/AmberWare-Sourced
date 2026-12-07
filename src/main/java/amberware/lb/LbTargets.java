package amberware.lb;

import amberware.modules.impl.combat.Aura;
import amberware.util.repository.friend.FriendUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;

public final class LbTargets {
    private LbTargets() {
    }

    public static boolean shouldBeAttacked(Entity entity) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!(entity instanceof LivingEntity living) || entity == mc.player || !living.isAlive()) return false;
        if (entity instanceof ArmorStandEntity) return false;
        if (entity instanceof PlayerEntity player) {
            return !player.isSpectator() && !FriendUtils.isFriend(player);
        }
        return entity instanceof Monster;
    }

    public static LivingEntity findEnemy(double range) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return null;
        LivingEntity best = null;
        double bestDistance = range * range;
        for (Entity entity : mc.world.getEntities()) {
            if (!shouldBeAttacked(entity)) continue;
            double distance = squaredBoxedDistance(entity);
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = (LivingEntity) entity;
            }
        }
        return best;
    }

    public static double squaredBoxedDistance(Entity entity) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var eyes = mc.player.getEyePos();
        var box = entity.getBoundingBox();
        double x = Math.max(box.minX - eyes.x, Math.max(0, eyes.x - box.maxX));
        double y = Math.max(box.minY - eyes.y, Math.max(0, eyes.y - box.maxY));
        double z = Math.max(box.minZ - eyes.z, Math.max(0, eyes.z - box.maxZ));
        return x * x + y * y + z * z;
    }

    public static boolean auraRunning() {
        Aura aura = Aura.getInstance();
        return aura != null && aura.isState();
    }

    public static LivingEntity auraTarget() {
        return auraRunning() ? Aura.target : null;
    }
}
