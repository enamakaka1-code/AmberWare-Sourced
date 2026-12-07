package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;

public class NoJumpDelay extends ModuleStructure {
    private final BooleanSetting onlyHolding = new BooleanSetting("Only Holding Jump",
            "Only clears the delay while the jump key is held").setValue(true);

    public NoJumpDelay() {
        super("NoJumpDelay", "Removes the delay between jumps when holding space", ModuleCategory.HVH);
        setSection("Movement");
        settings(onlyHolding);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null) return;
        if (onlyHolding.isValue() && !mc.options.jumpKey.isPressed()) return;
        mc.player.jumpingCooldown = 0;
    }
}
