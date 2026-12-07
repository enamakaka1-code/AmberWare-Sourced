package amberware.modules.impl.render.targetesp;

import amberware.modules.impl.combat.Aura;
import amberware.modules.impl.render.combatfx.EntityFilter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class TargetTracker {
    private final MinecraftClient mc = MinecraftClient.getInstance();

    private LivingEntity lastHit;
    private long lastHitTime;
    private LivingEntity current;
    private LivingEntity shown;
    private Vec3d anchor;
    private float width = 0.6f, height = 1.8f;
    private long lastUpdate;

    public void onHit(Entity entity) {
        if (entity instanceof LivingEntity living && living != mc.player) {
            lastHit = living;
            lastHitTime = System.currentTimeMillis();
        }
    }

    public void reset() {
        lastHit = null;
        current = null;
        shown = null;
        anchor = null;
    }

    public LivingEntity pick(boolean useAura, boolean useHits, boolean useLook, float memorySeconds, EntityFilter filter) {
        LivingEntity found = null;
        if (useAura) found = valid(Aura.target, filter);
        if (found == null && useHits && lastHit != null) {
            if (System.currentTimeMillis() - lastHitTime > memorySeconds * 1000.0f) lastHit = null;
            else found = valid(lastHit, filter);
        }
        if (found == null && useLook && mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity looked) {
            found = valid(looked, filter);
        }
        current = found;
        if (found != null) shown = found;
        return found;
    }

    private static LivingEntity valid(LivingEntity entity, EntityFilter filter) {
        if (entity == null || !entity.isAlive() || entity.isRemoved()) return null;
        return filter.accepts(entity) ? entity : null;
    }

    public LivingEntity shown() {
        return shown;
    }

    public boolean hasTarget() {
        return current != null;
    }

    public Vec3d updateAnchor(float partialTicks, boolean glide) {
        if (shown == null) return null;
        Vec3d target = shown.getLerpedPos(partialTicks);
        long now = System.currentTimeMillis();
        float dt = lastUpdate == 0 ? 1.0f : Math.min(0.25f, (now - lastUpdate) / 1000.0f);
        lastUpdate = now;
        if (anchor == null || !glide || anchor.squaredDistanceTo(target) > 400.0) {
            anchor = target;
            width = shown.getWidth();
            height = shown.getHeight();
        } else {
            float k = 1.0f - (float) Math.exp(-14.0f * dt);
            anchor = anchor.lerp(target, k);
            width = MathHelper.lerp(k, width, shown.getWidth());
            height = MathHelper.lerp(k, height, shown.getHeight());
        }
        return anchor;
    }

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }

    public float danger() {
        if (shown == null) return 0.0f;
        float max = Math.max(1.0f, shown.getMaxHealth());
        return MathHelper.clamp(1.0f - shown.getHealth() / max, 0.0f, 1.0f);
    }

    public float health() {
        return 1.0f - danger();
    }
}
