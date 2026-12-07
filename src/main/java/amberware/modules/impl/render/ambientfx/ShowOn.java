package amberware.modules.impl.render.ambientfx;

import amberware.IMinecraft;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.repository.friend.FriendUtils;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.function.Supplier;

public final class ShowOn implements IMinecraft {
    public final MultiSelectSetting who;
    public final SliderSettings range;

    public ShowOn(String[] options, String[] defaults, float defaultRange, float maxRange, Supplier<Boolean> visible) {
        Supplier<Boolean> v = visible == null ? () -> true : visible;
        this.who = new MultiSelectSetting("Show on", "Whose movement or position triggers the effect.")
                .value(options).selected(defaults).visible(v);
        this.range = new SliderSettings("Range", "Only entities this close to you get the effect.")
                .range(4f, maxRange).setValue(defaultRange).visible(() -> v.get() && hasOthers());
    }

    private boolean hasOthers() {
        return who.isSelected("Friends") || who.isSelected("Players") || who.isSelected("Mobs");
    }

    public boolean accepts(Entity e) {
        if (e == null || mc.player == null || e.isRemoved()) return false;
        if (e == mc.player) return who.isSelected("Self");
        if (e.squaredDistanceTo(mc.player) > range.getValue() * range.getValue()) return false;
        if (e instanceof PlayerEntity player) {
            if (player.isSpectator()) return false;
            if (FriendUtils.isFriend(player) && who.getList().contains("Friends")) return who.isSelected("Friends");
            return who.isSelected("Players");
        }
        return e instanceof LivingEntity && !(e instanceof ArmorStandEntity) && who.isSelected("Mobs");
    }

    public boolean wantsOthers() {
        return hasOthers();
    }
}
