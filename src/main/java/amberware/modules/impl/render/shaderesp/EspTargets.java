package amberware.modules.impl.render.shaderesp;

import net.minecraft.entity.Entity;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public final class EspTargets {
    public static final int MASK_PLAIN = 0xFFFFFF;
    public static final int MASK_FRIEND = 0x55FF55;

    private final Map<Entity, Integer> masks = Collections.synchronizedMap(new WeakHashMap<>());

    public void clear() {
        masks.clear();
    }

    public boolean isEmpty() {
        return masks.isEmpty();
    }

    public boolean contains(Entity entity) {
        return masks.containsKey(entity);
    }

    public void put(Entity entity, int rgb) {
        masks.put(entity, normalize(rgb));
    }

    public int maskOf(Entity entity) {
        Integer rgb = masks.get(entity);
        return rgb == null ? MASK_PLAIN : rgb;
    }

    private static int normalize(int rgb) {
        int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        if (max == 0) return MASK_PLAIN;
        float k = 255f / max;
        return (Math.round(r * k) << 16) | (Math.round(g * k) << 8) | Math.round(b * k);
    }
}
