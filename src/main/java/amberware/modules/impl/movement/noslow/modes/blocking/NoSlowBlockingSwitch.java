package amberware.modules.impl.movement.noslow.modes.blocking;

import amberware.events.api.EventHandler;
import amberware.lb.LbEventState;
import amberware.lb.LbNet;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbNetworkMovementTickEvent;
import amberware.modules.impl.movement.noslow.NoSlowInteractionTracker;
import amberware.modules.impl.movement.noslow.NoSlowMode;
import amberware.modules.impl.movement.noslow.NoSlowUtil;
import amberware.modules.module.setting.implement.SelectSetting;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;

import java.util.function.BooleanSupplier;

public class NoSlowBlockingSwitch extends NoSlowMode {
    private final SelectSetting timingMode = setting(new SelectSetting("Switch Timing",
            "When to switch slots around the movement packet.")
            .value("Pre And Post", "Pre", "Post").selected("Pre And Post"));

    public NoSlowBlockingSwitch(ModeGroup group, BooleanSupplier gate) {
        super(group, "Switch", gate);
    }

    private void switchAndBack() {
        int selected = mc.player.getInventory().getSelectedSlot();
        LbNet.send(new UpdateSelectedSlotC2SPacket((selected + 1) % 8));
        NoSlowUtil.sendHeldItemChange(selected);
    }

    @EventHandler
    public void onNetworkTick(LbNetworkMovementTickEvent event) {
        if (!live()) return;

        Hand blockingHand = NoSlowInteractionTracker.blockingHand();
        if (blockingHand == null) return;

        if (timingMode.isSelected("Pre")) {
            if (event.getState() == LbEventState.PRE) {
                NoSlowInteractionTracker.untracked(this::switchAndBack);
            }
        } else if (timingMode.isSelected("Post")) {
            if (event.getState() == LbEventState.POST) {
                NoSlowInteractionTracker.untracked(this::switchAndBack);
            }
        } else {
            if (event.getState() == LbEventState.PRE) {
                NoSlowInteractionTracker.untracked(() -> LbNet.send(new UpdateSelectedSlotC2SPacket(
                        (mc.player.getInventory().getSelectedSlot() + 1) % 8)));
            } else {
                NoSlowInteractionTracker.untracked(() -> {
                    NoSlowUtil.sendHeldItemChange(mc.player.getInventory().getSelectedSlot());
                    NoSlowUtil.sendSequenced(sequence -> new PlayerInteractItemC2SPacket(blockingHand, sequence,
                            mc.player.getYaw(), mc.player.getPitch()));
                });
            }
        }
    }
}
