package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.mixin.HvhAttackCooldownAccessor;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;

public class DelayRemover extends ModuleStructure {
    public DelayRemover() {
        super("DelayRemover", "Removes the click delay after a missed swing", ModuleCategory.HVH);
        setSection("Melee");
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null) return;
        ((HvhAttackCooldownAccessor) mc).amberware$setAttackCooldown(0);
    }
}
