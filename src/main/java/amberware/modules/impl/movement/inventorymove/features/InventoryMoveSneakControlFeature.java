package amberware.modules.impl.movement.inventorymove.features;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.inventorymove.InventoryMove;
import amberware.modules.module.setting.implement.SelectSetting;

public class InventoryMoveSneakControlFeature extends ToggleGroup {
    private final SelectSetting clientMode = setting(new SelectSetting("Sneak Client",
            "Sneaking while an inventory is open.")
            .value("Do Not Change", "Force Sneak", "Force No Sneak").selected("Do Not Change"));

    private final InventoryMove inventoryMove;

    public InventoryMoveSneakControlFeature(InventoryMove module) {
        super(module, "Sneak Control", "Forces sneaking on or off while an inventory is open.", false);
        this.inventoryMove = module;
        toggle.setVisible(() -> !module.isSafe());
    }

    @Override
    protected boolean selected() {
        return super.selected() && !inventoryMove.isSafe();
    }

    @EventHandler(Priority.LOW)
    public void onMovementInput(LbMovementInputEvent event) {
        if (!inventoryMove.isHandledScreenOpen()) return;

        if (clientMode.isSelected("Force Sneak")) {
            event.setSneak(true);
        } else if (clientMode.isSelected("Force No Sneak")) {
            event.setSneak(false);
        }
    }
}
