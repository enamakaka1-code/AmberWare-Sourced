package amberware.modules.impl.combat.criticals;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.lb.LbNet;
import amberware.lb.LbTargets;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbAttackEntityEvent;
import amberware.lb.event.LbSprintEvent;
import amberware.mixin.lb.criticals.LbCritPlayerAccessor;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;

public class CriticalsWhenSprinting extends ToggleGroup {
    private final Criticals criticals;

    public final SelectSetting stopSprinting = setting(new SelectSetting("Stop Sprinting",
            "How sprinting is stopped before a crit: Legit stops it in movement, OnNetwork only tells the server, OnAttack sends a stop right at the hit")
            .value("None", "Legit", "OnNetwork", "OnAttack").selected("Legit"));
    private final SliderSettings enemyInRange = setting(new SliderSettings("Sprint Range",
            "Only stops sprinting while an enemy is this close")
            .range(0f, 10f).setValue(4f));

    public CriticalsWhenSprinting(Criticals module) {
        super(module, "When Sprinting", "Lets you land critical hits while sprinting (not in Safe mode: Safe stops the sprint with your W key itself)", false);
        this.criticals = module;
    }

    public boolean running() {
        return isActive() && mc.player != null && !criticals.modes.is("Safe") && criticals.wouldDoCriticalHit(true)
                && LbTargets.findEnemy(enemyInRange.getValue()) != null;
    }

    @EventHandler(Priority.HIGH)
    public void onAttack(LbAttackEntityEvent event) {
        if (!running()) return;
        if (!(event.getEntity() instanceof net.minecraft.entity.LivingEntity)) return;

        LbCritPlayerAccessor accessor = (LbCritPlayerAccessor) mc.player;
        if (stopSprinting.isSelected("OnAttack") && accessor.amberware$critLastSprinting()) {
            LbNet.send(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
            accessor.amberware$critSetLastSprinting(false);
        }
    }

    @EventHandler
    public void onSprint(LbSprintEvent event) {
        if (!running()) return;

        LbSprintEvent.Source source = event.getSource();
        if (stopSprinting.isSelected("Legit")) {
            if (source == LbSprintEvent.Source.MOVEMENT_TICK || source == LbSprintEvent.Source.INPUT) {
                event.setSprint(false);
            }
        } else if (stopSprinting.isSelected("OnNetwork")) {
            if (source == LbSprintEvent.Source.NETWORK || source == LbSprintEvent.Source.INPUT) {
                event.setSprint(false);
            }
        }
    }

    public boolean shouldAttemptCritWhileSprinting() {
        return running() && stopSprinting.isSelected("None");
    }
}
