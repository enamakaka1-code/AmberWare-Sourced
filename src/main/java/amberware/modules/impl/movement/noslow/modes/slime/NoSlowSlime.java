package amberware.modules.impl.movement.noslow.modes.slime;

import amberware.events.api.EventHandler;
import amberware.lb.LbModule;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbBlockSlipperinessEvent;
import amberware.lb.event.LbBlockVelocityMultiplierEvent;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.SlimeBlock;

public class NoSlowSlime extends ToggleGroup {
    private final SliderSettings multiplier = setting(new SliderSettings("Slime Multiplier",
            "Walking speed on slime blocks (1 = normal ground).").range(0.4f, 2f).setValue(1f));

    public NoSlowSlime(LbModule module) {
        super(module, "Slime Block", "No slowdown, sliding or bouncing on slime blocks.", true);
    }

    public boolean runningNow() {
        return module.running() && enabled();
    }

    @EventHandler
    public void onBlockSlipperiness(LbBlockSlipperinessEvent event) {
        if (event.getBlock() instanceof SlimeBlock) {
            event.setSlipperiness(0.6f);
        }
    }

    @EventHandler
    public void onBlockVelocity(LbBlockVelocityMultiplierEvent event) {
        if (event.getBlock() instanceof SlimeBlock) {
            event.setMultiplier(multiplier.getValue());
        }
    }
}
