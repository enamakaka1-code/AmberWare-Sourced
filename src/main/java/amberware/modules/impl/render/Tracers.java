package amberware.modules.impl.render;

import lombok.Getter;
import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;

@Getter
public class Tracers extends ModuleStructure {
    private final BooleanSetting playersOnly = new BooleanSetting("Players Only", "Players Only").setValue(true);
    private final ColorSetting color = new ColorSetting("Tracer Color", "Tracer Color");

    public Tracers() {
        super("Tracers", "Draws lines from crosshair to entities", ModuleCategory.RENDER);
        settings(playersOnly, color);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) return;
    }
}
