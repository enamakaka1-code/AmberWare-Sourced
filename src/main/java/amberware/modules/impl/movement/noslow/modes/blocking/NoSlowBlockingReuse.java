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
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.function.BooleanSupplier;

public class NoSlowBlockingReuse extends NoSlowMode {
    private final SelectSetting timingMode = setting(new SelectSetting("Reuse Timing",
            "When to release and re-block around the movement packet.")
            .value("Pre And Post", "Pre", "Post").selected("Pre And Post"));

    public NoSlowBlockingReuse(ModeGroup group, BooleanSupplier gate) {
        super(group, "Reuse", gate);
    }

    private static void release() {
        LbNet.send(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, Direction.DOWN));
    }

    private void reuse(Hand blockingHand) {
        NoSlowUtil.sendSequenced(sequence ->
                new PlayerInteractItemC2SPacket(blockingHand, sequence, mc.player.getYaw(), mc.player.getPitch()));
    }

    @EventHandler
    public void onNetworkTick(LbNetworkMovementTickEvent event) {
        if (!live()) return;

        Hand blockingHand = NoSlowInteractionTracker.blockingHand();
        if (blockingHand != null) {
            if (timingMode.isSelected("Pre")) {
                if (event.getState() == LbEventState.PRE) {
                    NoSlowInteractionTracker.untracked(() -> {
                        release();
                        reuse(blockingHand);
                    });
                }
            } else if (timingMode.isSelected("Post")) {
                if (event.getState() == LbEventState.POST) {
                    NoSlowInteractionTracker.untracked(() -> {
                        release();
                        reuse(blockingHand);
                    });
                }
            } else {
                if (event.getState() == LbEventState.PRE) {
                    NoSlowInteractionTracker.untracked(NoSlowBlockingReuse::release);
                } else {
                    NoSlowInteractionTracker.untracked(() -> reuse(blockingHand));
                }
            }
        }

        Hand hand = NoSlowInteractionTracker.blockingHand();
        if (hand != null && event.getState() == LbEventState.POST) {
            NoSlowInteractionTracker.untracked(() -> reuse(hand));
        }
    }
}
