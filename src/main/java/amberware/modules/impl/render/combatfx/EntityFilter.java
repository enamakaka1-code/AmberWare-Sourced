package amberware.modules.impl.render.combatfx;

import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.repository.friend.FriendUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;

import java.util.function.Supplier;

public final class EntityFilter {
    public static final String SELF = "Self", FRIENDS = "Friends", PLAYERS = "Players", HOSTILES = "Hostiles", MOBS = "Other mobs";

    public final MultiSelectSetting showOn;
    public final SliderSettings range;

    public EntityFilter(String label, Supplier<Boolean> visible, float defaultRange, String... defaults) {
        Supplier<Boolean> v = visible == null ? () -> true : visible;
        this.showOn = new MultiSelectSetting(label, "Which entities this effect is shown for.")
                .value(SELF, FRIENDS, PLAYERS, HOSTILES, MOBS)
                .selected(defaults)
                .visible(v);
        this.range = new SliderSettings("Range", "Maximum distance from you, in blocks.")
                .range(4.0f, 128.0f).setValue(defaultRange)
                .visible(v);
    }

    public boolean accepts(Entity entity) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (entity == null || mc.player == null) return false;
        if (!(entity instanceof LivingEntity)) return false;
        if (entity != mc.player && entity.squaredDistanceTo(mc.player) > range.getValue() * range.getValue()) return false;
        return kindAllowed(entity);
    }

    public boolean kindAllowed(Entity entity) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (entity == mc.player) return showOn.isSelected(SELF);
        if (entity instanceof PlayerEntity) {
            return FriendUtils.isFriend(entity) ? showOn.isSelected(FRIENDS) : showOn.isSelected(PLAYERS);
        }
        if (entity instanceof Monster) return showOn.isSelected(HOSTILES);
        return showOn.isSelected(MOBS);
    }
}
