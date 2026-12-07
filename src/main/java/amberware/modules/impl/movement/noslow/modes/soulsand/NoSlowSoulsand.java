package amberware.modules.impl.movement.noslow.modes.soulsand;

import amberware.events.api.EventHandler;
import amberware.lb.LbModule;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbBlockVelocityMultiplierEvent;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.SoulSandBlock;

public class NoSlowSoulsand extends ToggleGroup {
    public final SliderSettings multiplier = setting(new SliderSettings("Soulsand Multiplier",
            "Walking speed on soul sand (1 = normal ground).").range(0.4f, 2f).setValue(1f));

    public NoSlowSoulsand(LbModule module) {
        super(module, "Soulsand", "No slowdown on soul sand.", true);
    }

    @EventHandler
    public void onBlockVelocity(LbBlockVelocityMultiplierEvent event) {
        if (event.getBlock() instanceof SoulSandBlock) {
            event.setMultiplier(multiplier.getValue());
        }
    }
}
