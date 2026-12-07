package amberware.modules.impl.movement.inventorymove.features;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbSprintEvent;
import amberware.modules.impl.movement.inventorymove.InventoryMove;
import amberware.modules.module.setting.implement.SelectSetting;

public class InventoryMoveSprintControlFeature extends ToggleGroup {
    private final SelectSetting clientMode = setting(new SelectSetting("Sprint Client",
            "Sprinting on your side while an inventory is open.")
            .value("Do Not Change", "Force Sprint", "Force No Sprint").selected("Do Not Change"));

    private final SelectSetting serverMode = setting(new SelectSetting("Sprint Server",
            "Sprinting the server sees while an inventory is open.")
            .value("Do Not Change", "Force Sprint", "Force No Sprint").selected("Do Not Change"));

    private final InventoryMove inventoryMove;

    public InventoryMoveSprintControlFeature(InventoryMove module) {
        super(module, "Sprint Control", "Forces sprinting on or off while an inventory is open.", false);
        this.inventoryMove = module;
        toggle.setVisible(() -> !module.isSafe());
    }

    @Override
    protected boolean selected() {
        return super.selected() && !inventoryMove.isSafe();
    }

    @EventHandler(Priority.LOW)
    public void onSprint(LbSprintEvent event) {
        if (!inventoryMove.isHandledScreenOpen()) return;

        if (event.getSource() == LbSprintEvent.Source.MOVEMENT_TICK || event.getSource() == LbSprintEvent.Source.INPUT) {
            if (clientMode.isSelected("Force Sprint")) {
                if (event.getDirectionalInput().isMoving()) {
                    event.setSprint(true);
                }
            } else if (clientMode.isSelected("Force No Sprint")) {
                event.setSprint(false);
            }
        }

        if (event.getSource() == LbSprintEvent.Source.NETWORK || event.getSource() == LbSprintEvent.Source.INPUT) {
            if (serverMode.isSelected("Force Sprint")) {
                if (event.getDirectionalInput().isMoving()) {
                    event.setSprint(true);
                }
            } else if (serverMode.isSelected("Force No Sprint")) {
                event.setSprint(false);
            }
        }
    }
}
