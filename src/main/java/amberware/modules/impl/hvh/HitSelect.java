package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.InteractEntityEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.entity.LivingEntity;

public class HitSelect extends ModuleStructure {
    private final SliderSettings threshold = new SliderSettings("Cooldown", "Minimum attack charge (0-1) needed before a hit goes through")
            .range(0.5f, 1f).setValue(0.92f);
    private final BooleanSetting checkHurt = new BooleanSetting("Hurt Check", "Skips hits while the target can't take damage yet").setValue(true);
    private final SliderSettings tolerance = new SliderSettings("Hurt Tolerance", "Ticks of invulnerability left that still count as ready, to make up for ping")
            .range(0, 5).setValue(0f).visible(checkHurt::isValue);

    public HitSelect() {
        super("HitSelect", "Only lets an attack through when it will actually count", ModuleCategory.HVH);
        setSection("Melee");
        settings(threshold, checkHurt, tolerance);
    }

    @EventHandler(Priority.HIGHEST)
    public void onAttack(InteractEntityEvent event) {
        if (mc.player == null || event.isCancelled()) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;

        if (mc.player.getAttackCooldownProgress(0.5f) < threshold.getValue()) {
            event.cancel();
            return;
        }
        if (checkHurt.isValue()) {
            int invulnerableTicks = Math.max(target.hurtTime, target.timeUntilRegen - 10);
            if (invulnerableTicks > tolerance.getInt()) event.cancel();
        }
    }
}
