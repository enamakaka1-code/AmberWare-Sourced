package amberware.modules.impl.render.damagenumbers;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

public final class DamageTracker {
    public interface Listener {
        void onChange(LivingEntity entity, float amount, boolean heal, boolean crit, boolean byYou);
    }

    private static final long YOUR_HIT_WINDOW_MS = 1200L;
    private static final long CRIT_WINDOW_MS = 400L;

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final Map<Integer, Float> lastHealth = new HashMap<>();
    private final Map<Integer, Long> yourHits = new HashMap<>();
    private final Map<Integer, Long> crits = new HashMap<>();

    public void markYourHit(int entityId) {
        yourHits.put(entityId, System.currentTimeMillis());
    }

    public void markCrit(int entityId) {
        crits.put(entityId, System.currentTimeMillis());
    }

    public void tick(Predicate<Entity> accept, Listener listener) {
        if (mc.world == null || mc.player == null) return;
        long now = System.currentTimeMillis();
        yourHits.entrySet().removeIf(e -> now - e.getValue() > YOUR_HIT_WINDOW_MS);
        crits.entrySet().removeIf(e -> now - e.getValue() > CRIT_WINDOW_MS);
        Map<Integer, Float> seen = new HashMap<>();
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || !accept.test(entity)) continue;
            float health = living.getHealth() + (living instanceof PlayerEntity ? living.getAbsorptionAmount() : 0.0f);
            seen.put(living.getId(), health);
            Float before = lastHealth.get(living.getId());
            if (before == null) continue;
            float delta = before - health;
            if (Math.abs(delta) < 0.05f) continue;
            boolean byYou = yourHits.containsKey(living.getId());
            boolean crit = delta > 0 && crits.containsKey(living.getId());
            listener.onChange(living, Math.abs(delta), delta < 0, crit, byYou);
        }
        lastHealth.clear();
        lastHealth.putAll(seen);
    }

    public void reset() {
        lastHealth.clear();
        yourHits.clear();
        crits.clear();
    }
}
