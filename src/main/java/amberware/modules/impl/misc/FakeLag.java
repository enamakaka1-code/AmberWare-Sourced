package amberware.modules.impl.misc;

import lombok.Getter;
import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;

@Getter
public class FakeLag extends ModuleStructure {
    private final SliderSettings delay = new SliderSettings("Lag Delay (ms)", "Lag Delay (ms)").range(50.0f, 1000.0f).setValue(200.0f);

    public FakeLag() {
        super("FakeLag", "Simulates network latency/lag spikes", ModuleCategory.MISC);
        settings(delay);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) return;
    }
}
