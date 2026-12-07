package amberware.modules.impl.combat.criticals.modes;

import amberware.events.api.EventHandler;
import amberware.lb.LbPriority;
import amberware.lb.LbTargets;
import amberware.lb.LbTimer;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.combat.criticals.Criticals;
import amberware.modules.module.setting.implement.SliderSettings;

public class CriticalsTimer extends Mode {
    private final Criticals criticals;

    private final SliderSettings speed = setting(new SliderSettings("Timer Speed", "Game speed while a crit is possible")
            .range(0.1f, 1f).setValue(0.8f));
    private final SliderSettings range = setting(new SliderSettings("Timer Range", "Only slows down while an enemy is this close")
            .range(0f, 10f).setValue(4f));

    public CriticalsTimer(Criticals module, ModeGroup group) {
        super(group, "Timer");
        this.criticals = module;
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (LbTargets.findEnemy(range.getValue()) == null) {
            return;
        }

        if (criticals.wouldDoCriticalHit(true)) {
            LbTimer.request(speed.getValue(), LbPriority.IMPORTANT_FOR_USAGE_1, criticals);
        }
    }
}
