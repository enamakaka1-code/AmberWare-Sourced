package amberware.modules.impl.movement.noslow.modes.honey;

import amberware.events.api.EventHandler;
import amberware.lb.LbModule;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbBlockVelocityMultiplierEvent;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.HoneyBlock;

public class NoSlowHoney extends ToggleGroup {
    public final SliderSettings multiplier = setting(new SliderSettings("Honey Multiplier",
            "Walking speed on honey blocks (1 = normal ground).").range(0.4f, 2f).setValue(1f));

    public NoSlowHoney(LbModule module) {
        super(module, "Honey Block", "No slowdown on honey blocks.", true);
    }

    @EventHandler
    public void onBlockVelocity(LbBlockVelocityMultiplierEvent event) {
        if (event.getBlock() instanceof HoneyBlock) {
            event.setMultiplier(multiplier.getValue());
        }
    }
}
