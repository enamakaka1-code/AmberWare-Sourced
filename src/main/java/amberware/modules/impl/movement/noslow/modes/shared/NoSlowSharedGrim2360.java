package amberware.modules.impl.movement.noslow.modes.shared;

import amberware.events.api.EventHandler;
import amberware.lb.LbEventState;
import amberware.lb.LbNet;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbNetworkMovementTickEvent;
import amberware.modules.impl.movement.noslow.NoSlowInteractionTracker;
import amberware.modules.impl.movement.noslow.NoSlowMode;
import amberware.modules.impl.movement.noslow.NoSlowUtil;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Hand;

import java.util.function.BooleanSupplier;

public class NoSlowSharedGrim2360 extends NoSlowMode {
    public NoSlowSharedGrim2360(ModeGroup group, BooleanSupplier gate) {
        super(group, "Grim2360", gate);
    }

    @EventHandler
    public void onNetworkTick(LbNetworkMovementTickEvent event) {
        if (!live()) return;

        if (mc.player.isUsingItem() && event.getState() == LbEventState.PRE) {
            Hand hand = mc.player.getActiveHand();

            if (hand == Hand.MAIN_HAND) {
                NoSlowInteractionTracker.untracked(() -> {
                    LbNet.send(new PlayerInteractItemC2SPacket(Hand.OFF_HAND, 0, mc.player.getYaw(), mc.player.getPitch()));
                });
            } else if (hand == Hand.OFF_HAND) {
                NoSlowInteractionTracker.untracked(() -> {
                    int slot = mc.player.getInventory().getSelectedSlot();
                    NoSlowUtil.sendHeldItemChange(slot % 8 + 1);
                    NoSlowUtil.sendHeldItemChange(slot % 7 + 2);
                    NoSlowUtil.sendHeldItemChange(slot);
                });
            }
        }
    }
}
