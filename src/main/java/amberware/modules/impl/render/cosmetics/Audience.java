package amberware.modules.impl.render.cosmetics;

import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.repository.friend.FriendUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Supplier;

public final class Audience {
    public final MultiSelectSetting showOn;
    public final SliderSettings range;
    public final SliderSettings fadeTime;

    private final Map<Integer, float[]> fades = new HashMap<>();
    private long lastSweep;

    public Audience(String defaultSelection, Supplier<Boolean> visible) {
        Supplier<Boolean> v = visible == null ? () -> true : visible;
        this.showOn = new MultiSelectSetting("Show on", "Who gets the effect on your screen. Only you can see it.")
                .value("Self", "Friends", "Players")
                .selected(defaultSelection.split(","));
        this.showOn.visible(v);
        this.range = new SliderSettings("Max distance", "Players further away than this don't get the effect.")
                .range(4f, 96f).setValue(48f).visible(v);
        this.fadeTime = new SliderSettings("Fade time", "Seconds the effect takes to appear or disappear.")
                .range(0.05f, 1.5f).setValue(0.35f).visible(v);
    }

    public boolean wants(int entityId) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return false;
        if (entityId == mc.player.getId()) return showOn.isSelected("Self");
        Entity entity = mc.world.getEntityById(entityId);
        if (!(entity instanceof PlayerEntity)) return false;
        if (entity.squaredDistanceTo(mc.player) > range.getValue() * range.getValue()) return false;
        boolean friend = FriendUtils.isFriend(entity);
        return friend ? showOn.isSelected("Friends") || showOn.isSelected("Players") : showOn.isSelected("Players");
    }

    public float fade(int entityId, boolean enabled) {
        long now = System.nanoTime();
        float[] slot = fades.computeIfAbsent(entityId, id -> new float[]{0f, Float.NaN});
        float dt = Float.isNaN(slot[1]) ? 0f : Math.min(0.1f, (now / 1e9f) - slot[1]);
        slot[1] = now / 1e9f;
        float target = enabled && wants(entityId) ? 1f : 0f;
        float step = dt / Math.max(0.01f, fadeTime.getValue());
        slot[0] = target > slot[0] ? Math.min(target, slot[0] + step) : Math.max(target, slot[0] - step);
        if (now - lastSweep > 5_000_000_000L) sweep(now);
        return smooth(slot[0]);
    }

    private void sweep(long now) {
        lastSweep = now;
        Iterator<Map.Entry<Integer, float[]>> it = fades.entrySet().iterator();
        while (it.hasNext()) {
            float[] slot = it.next().getValue();
            if (slot[0] <= 0f && now / 1e9f - slot[1] > 5f) it.remove();
        }
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }
}
