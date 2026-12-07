package amberware.util.combat;

import amberware.modules.impl.combat.Aura;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;

public final class CombatTargets {
    private static LivingEntity lastHit;
    private static long lastHitTime;

    private CombatTargets() {}

    public static void record(Entity target) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (target instanceof LivingEntity living && living != mc.player) {
            lastHit = living;
            lastHitTime = System.currentTimeMillis();
        }
    }

    public static LivingEntity lastHit(float memorySeconds) {
        if (lastHit == null) return null;
        if (System.currentTimeMillis() - lastHitTime > memorySeconds * 1000f || !usable(lastHit)) {
            lastHit = null;
            return null;
        }
        return lastHit;
    }

    public static LivingEntity pick(boolean aura, boolean hits, boolean looking, float memorySeconds) {
        if (aura && usable(Aura.target)) return Aura.target;
        if (hits) {
            LivingEntity hit = lastHit(memorySeconds);
            if (hit != null) return hit;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (looking && mc.crosshairTarget instanceof EntityHitResult result
                && result.getEntity() instanceof LivingEntity living && usable(living)) {
            return living;
        }
        return null;
    }

    public static void clear() {
        lastHit = null;
    }

    private static boolean usable(LivingEntity entity) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return entity != null && entity != mc.player && entity.isAlive() && !entity.isRemoved()
                && mc.world != null && entity.getEntityWorld() == mc.world;
    }
}
