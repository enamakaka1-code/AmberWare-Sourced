package amberware.modules.impl.render;

import lombok.Getter;
import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;

@Getter
public class Chams extends ModuleStructure {
    private final BooleanSetting playersOnly = new BooleanSetting("Players Only", "Players Only").setValue(true);
    private final BooleanSetting handChams = new BooleanSetting("Hand Chams", "Hand Chams").setValue(false);

    public Chams() {
        super("Chams", "Renders entities visible through walls", ModuleCategory.RENDER);
        settings(playersOnly, handChams);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) return;
    }
}
