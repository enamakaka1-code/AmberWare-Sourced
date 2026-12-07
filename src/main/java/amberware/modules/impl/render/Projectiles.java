package amberware.modules.impl.render;

import lombok.Getter;
import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;

@Getter
public class Projectiles extends ModuleStructure {
    private final BooleanSetting landingPoint = new BooleanSetting("Draw Landing Box", "Draw Landing Box").setValue(true);

    public Projectiles() {
        super("Projectiles", "Draws trajectory line of thrown items/arrows", ModuleCategory.RENDER);
        settings(landingPoint);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) return;
    }
}
