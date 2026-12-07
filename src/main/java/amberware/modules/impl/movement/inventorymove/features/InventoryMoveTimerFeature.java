package amberware.modules.impl.movement.inventorymove.features;

import amberware.events.api.EventHandler;
import amberware.lb.LbPriority;
import amberware.lb.LbTimer;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.inventorymove.InventoryMove;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.gui.screen.ingame.HandledScreen;

public class InventoryMoveTimerFeature extends ToggleGroup {
    private final SliderSettings speed = setting(new SliderSettings("Timer Speed",
            "Game speed while an inventory is open.").range(0.1f, 2f).setValue(1f));

    private final InventoryMove inventoryMove;

    public InventoryMoveTimerFeature(InventoryMove module) {
        super(module, "Timer", "Changes the game speed while an inventory is open.", false);
        this.inventoryMove = module;
        toggle.setVisible(() -> !module.isSafe());
    }

    @Override
    protected boolean selected() {
        return super.selected() && !inventoryMove.isSafe();
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (mc.currentScreen instanceof HandledScreen<?>) {
            LbTimer.request(speed.getValue(), LbPriority.IMPORTANT_FOR_USAGE_2, module);
        }
    }
}
