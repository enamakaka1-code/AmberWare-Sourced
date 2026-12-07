package amberware.modules.impl.combat.criticals;

import amberware.events.api.EventHandler;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbAttackEntityEvent;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

public class CriticalsVisuals extends ToggleGroup {
    private final Criticals criticals;

    public final BooleanSetting fake = setting(new BooleanSetting("Fake",
            "Shows the particles on every hit, even when it is not a critical hit").setValue(false));
    private final SliderSettings critical = setting(new SliderSettings("Critical",
            "How many bursts of crit particles to show per hit").range(0, 20).setValue(1));
    private final SliderSettings magic = setting(new SliderSettings("Magic",
            "How many bursts of enchanted-hit particles to show per hit").range(0, 20).setValue(0));

    public CriticalsVisuals(Criticals module) {
        super(module, "Visuals", "Shows extra critical hit particles", false);
        this.criticals = module;
    }

    @EventHandler
    public void onAttack(LbAttackEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity)) {
            return;
        }

        if (!fake.isValue() && !criticals.wouldDoCriticalHit()) {
            return;
        }

        showCriticals(event.getEntity());
    }

    public void showCriticals(Entity entity) {
        if (!enabled() || mc.player == null) {
            return;
        }

        for (int i = 0; i < critical.getInt(); i++) {
            mc.player.addCritParticles(entity);
        }

        for (int i = 0; i < magic.getInt(); i++) {
            mc.player.addEnchantedHitParticles(entity);
        }
    }
}
