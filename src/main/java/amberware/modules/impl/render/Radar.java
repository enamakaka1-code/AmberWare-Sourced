package amberware.modules.impl.render;

import lombok.Getter;
import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;

@Getter
public class Radar extends ModuleStructure {
    private final SliderSettings size = new SliderSettings("Radar Size", "Radar Size").range(50.0f, 200.0f).setValue(100.0f);
    private final SliderSettings zoom = new SliderSettings("Radar Zoom", "Radar Zoom").range(0.5f, 5.0f).setValue(1.5f);

    public Radar() {
        super("Radar", "Renders 2D radar overlay showing nearby players", ModuleCategory.RENDER);
        settings(size, zoom);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) return;
    }
}
