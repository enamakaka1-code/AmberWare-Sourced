package amberware.modules.impl.combat.velocity;

import amberware.mixin.lb.knockback.LbVelocityPacketAccessor;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

public final class VelocityUtil {
    private VelocityUtil() {
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    public static boolean isLocalPlayerVelocity(Packet<?> packet, boolean considerExplosion) {
        ClientPlayerEntity player = mc().player;
        if (packet instanceof EntityVelocityUpdateS2CPacket velocity) {
            return player != null && velocity.getEntityId() == player.getId();
        }
        if (packet instanceof ExplosionS2CPacket explosion) {
            return explosion.playerKnockback().isPresent() && considerExplosion;
        }
        return false;
    }

    public static boolean isLocalPlayerVelocity(Packet<?> packet) {
        return isLocalPlayerVelocity(packet, true);
    }

    public static boolean isLocalPlayerDamage(Packet<?> packet) {
        ClientPlayerEntity player = mc().player;
        return player != null && packet instanceof EntityDamageS2CPacket damage && damage.entityId() == player.getId();
    }

    public static void setPacketVelocity(EntityVelocityUpdateS2CPacket packet, double x, double y, double z) {
        ((LbVelocityPacketAccessor) packet).amberware$setVelocity(new Vec3d(x, y, z));
    }

    public static boolean chance(float percentage) {
        if (percentage <= 0f) return false;
        if (percentage >= 100f) return true;
        return ThreadLocalRandom.current().nextFloat() * 100f < percentage;
    }

    private static int round(SliderSettings setting) {
        return Math.round(setting.getValue());
    }

    public static int randomInt(SliderSettings min, SliderSettings max) {
        int a = round(min), b = round(max);
        int lo = Math.min(a, b), hi = Math.max(a, b);
        return lo == hi ? lo : ThreadLocalRandom.current().nextInt(lo, hi + 1);
    }

    public static int maxInt(SliderSettings min, SliderSettings max) {
        return Math.max(round(min), round(max));
    }

    public static boolean inRange(int value, SliderSettings min, SliderSettings max) {
        int a = round(min), b = round(max);
        return value >= Math.min(a, b) && value <= Math.max(a, b);
    }

    public static float randomFloat(SliderSettings min, SliderSettings max) {
        float a = min.getValue(), b = max.getValue();
        float lo = Math.min(a, b), hi = Math.max(a, b);
        return lo == hi ? lo : lo + ThreadLocalRandom.current().nextFloat() * (hi - lo);
    }

    public static float lower(SliderSettings min, SliderSettings max) {
        return Math.min(min.getValue(), max.getValue());
    }

    public static float upper(SliderSettings min, SliderSettings max) {
        return Math.max(min.getValue(), max.getValue());
    }

    public static EntityHitResult findEntityInCrosshair(double range, float yaw, float pitch, Predicate<Entity> predicate) {
        Entity camera = mc().getCameraEntity();
        if (camera == null) return null;
        Vec3d eyes = camera.getEyePos();
        Vec3d direction = Vec3d.fromPolar(pitch, yaw);
        Vec3d end = eyes.add(direction.x * range, direction.y * range, direction.z * range);
        Box box = camera.getBoundingBox().stretch(direction.multiply(range)).expand(1.0, 1.0, 1.0);
        Predicate<Entity> filter = predicate == null ? EntityPredicates.CAN_HIT : EntityPredicates.CAN_HIT.and(predicate);
        return net.minecraft.entity.projectile.ProjectileUtil.raycast(camera, eyes, end, box, filter, range * range);
    }

    public static EntityHitResult isLookingAtEntity(Entity target, double range, float yaw, float pitch) {
        return findEntityInCrosshair(range, yaw, pitch, entity -> !entity.isSpectator() && entity.canHit() && entity == target);
    }

    public static BlockHitResult traceFromPlayer(float yaw, float pitch) {
        ClientPlayerEntity player = mc().player;
        Entity camera = mc().getCameraEntity();
        double range = Math.max(player.getBlockInteractionRange(), player.getEntityInteractionRange());
        Vec3d start = player.getCameraPosVec(1f);
        Vec3d direction = Vec3d.fromPolar(pitch, yaw);
        Vec3d end = start.add(direction.x * range, direction.y * range, direction.z * range);
        return player.getEntityWorld().raycast(new RaycastContext(start, end, RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, camera != null ? camera : player));
    }
}
