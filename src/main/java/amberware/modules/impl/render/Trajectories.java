package amberware.modules.impl.render;

import lombok.Getter;
import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;

@Getter
public class Trajectories extends ModuleStructure {
    public Trajectories() {
        super("Trajectories", "Renders thrown item trajectory arcs", ModuleCategory.RENDER);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) return;
    }
}
