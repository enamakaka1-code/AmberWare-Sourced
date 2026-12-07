package amberware.modules.impl.movement.noslow.modes.blocking;

import amberware.events.api.EventHandler;
import amberware.lb.LbEventState;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbNetworkMovementTickEvent;
import amberware.modules.impl.movement.noslow.NoSlowInteractionTracker;
import amberware.modules.impl.movement.noslow.NoSlowMode;
import amberware.modules.impl.movement.noslow.NoSlowUtil;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Hand;

import java.util.function.BooleanSupplier;

public class NoSlowBlockingInteract extends NoSlowMode {
    public NoSlowBlockingInteract(ModeGroup group, BooleanSupplier gate) {
        super(group, "Interact", gate);
    }

    @EventHandler
    public void onNetworkTick(LbNetworkMovementTickEvent event) {
        if (!live()) return;

        Hand blockingHand = NoSlowInteractionTracker.blockingHand();
        if (blockingHand != null && event.getState() == LbEventState.POST) {
            NoSlowInteractionTracker.untracked(() -> {
                NoSlowUtil.sendHeldItemChange(mc.player.getInventory().getSelectedSlot());
                NoSlowUtil.sendSequenced(sequence -> new PlayerInteractItemC2SPacket(blockingHand, sequence,
                        mc.player.getYaw(), mc.player.getPitch()));
            });
        }
    }
}
