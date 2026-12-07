package amberware.modules.impl.movement.noslow.modes.sneaking;

import amberware.events.api.EventHandler;
import amberware.lb.LbModule;
import amberware.lb.ModeGroup;
import amberware.lb.NoneMode;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbPlayerSneakMultiplierEvent;
import amberware.modules.module.setting.implement.SliderSettings;

public class NoSlowSneaking extends ToggleGroup {
    private final SliderSettings minMultiplier = setting(new SliderSettings("Min Multiplier",
            "Lowest speed while sneaking (vanilla 0.3, 1 = full speed).").range(0.3f, 1f).setValue(1f));

    public final ModeGroup modes = new ModeGroup(module, this, "Sneaking Mode",
            "Trick used to stop the server from slowing you while sneaking (old servers through ViaFabricPlus only).",
            "None");

    public NoSlowSneaking(LbModule module) {
        super(module, "Sneaking", "No slowdown while sneaking.", true);
        new NoneMode(modes);
        new NoSlowSneakingSwitch(modes, this::live);
        new NoSlowSneakingAAC5(modes, this::live);
    }

    public boolean live() {
        return mc.player != null && mc.player.isSneaking();
    }

    @EventHandler
    public void onSneakMultiplier(LbPlayerSneakMultiplierEvent event) {
        if (!live()) return;
        event.setMultiplier(Math.max(event.getMultiplier(), minMultiplier.getValue()));
    }
}
