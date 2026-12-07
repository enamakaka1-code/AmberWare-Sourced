package amberware.modules.impl.movement.noslow.modes.shared;

import amberware.events.api.EventHandler;
import amberware.lb.LbEventState;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbNetworkMovementTickEvent;
import amberware.modules.impl.movement.noslow.NoSlowInteractionTracker;
import amberware.modules.impl.movement.noslow.NoSlowMode;
import amberware.modules.impl.movement.noslow.NoSlowUtil;

import java.util.function.BooleanSupplier;

public class NoSlowSharedGrim2364MC18 extends NoSlowMode {
    public NoSlowSharedGrim2364MC18(ModeGroup group, BooleanSupplier gate) {
        super(group, "Grim2364-1.8", gate);
    }

    @EventHandler
    public void onNetworkTick(LbNetworkMovementTickEvent event) {
        if (!live()) return;

        if (mc.player.isUsingItem() && event.getState() == LbEventState.PRE) {
            NoSlowInteractionTracker.untracked(() -> {
                int slot = mc.player.getInventory().getSelectedSlot();
                NoSlowUtil.sendHeldItemChange(slot % 8 + 1);
                NoSlowUtil.sendHeldItemChange(slot % 7 + 2);
                NoSlowUtil.sendHeldItemChange(slot);
            });
        }
    }
}
