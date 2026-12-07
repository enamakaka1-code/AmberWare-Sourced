package amberware.modules.impl.render.killeffect;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

public final class KillDetector {
    private static final long KILL_WINDOW_MS = 6500L;
    private static final long DUPLICATE_WINDOW_MS = 1000L;

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final Map<Integer, Long> recentHits = new HashMap<>();
    private final Map<Integer, Long> fired = new HashMap<>();
    private final Map<Integer, LivingEntity> watched = new HashMap<>();

    public void onHit(Entity entity) {
        if (entity instanceof LivingEntity living && living != mc.player) {
            recentHits.put(living.getId(), System.currentTimeMillis());
            watched.put(living.getId(), living);
        }
    }

    public void onDeath(LivingEntity entity, boolean anyone, Consumer<LivingEntity> fire) {
        if (anyone || isMine(entity)) emit(entity, fire);
    }

    public void tick(Consumer<LivingEntity> fire) {
        long now = System.currentTimeMillis();
        recentHits.entrySet().removeIf(e -> now - e.getValue() > KILL_WINDOW_MS);
        fired.entrySet().removeIf(e -> now - e.getValue() > 5000L);
        watched.entrySet().removeIf(e -> {
            LivingEntity living = e.getValue();
            if (!recentHits.containsKey(e.getKey())) return true;
            if (!living.isAlive() || living.getHealth() <= 0.0f) {
                emit(living, fire);
                return true;
            }
            return living.isRemoved();
        });
    }

    private boolean isMine(LivingEntity entity) {
        Long hit = recentHits.get(entity.getId());
        return hit != null && System.currentTimeMillis() - hit <= KILL_WINDOW_MS;
    }

    private void emit(LivingEntity entity, Consumer<LivingEntity> fire) {
        long now = System.currentTimeMillis();
        Long last = fired.get(entity.getId());
        if (last != null && now - last < DUPLICATE_WINDOW_MS) return;
        fired.put(entity.getId(), now);
        recentHits.remove(entity.getId());
        fire.accept(entity);
    }

    public void reset() {
        recentHits.clear();
        fired.clear();
        watched.clear();
    }
}
