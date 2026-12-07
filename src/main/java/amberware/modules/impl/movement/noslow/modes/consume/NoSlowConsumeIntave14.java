package amberware.modules.impl.movement.noslow.modes.consume;

import amberware.events.api.EventHandler;
import amberware.lb.LbEventState;
import amberware.lb.LbNet;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbNetworkMovementTickEvent;
import amberware.modules.impl.movement.noslow.NoSlowMode;
import amberware.modules.module.setting.implement.SelectSetting;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.math.Direction;

import java.util.function.BooleanSupplier;

public class NoSlowConsumeIntave14 extends NoSlowMode {
    private final SelectSetting mode = setting(new SelectSetting("Intave14 Mode",
            "Release: release every tick and stop eating client-side after 3 ticks. New: release on the first ticks only.")
            .value("Release", "New").selected("Release"));

    public NoSlowConsumeIntave14(ModeGroup group, BooleanSupplier gate) {
        super(group, "Intave14", gate);
    }

    private void releasePacket() {
        LbNet.send(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.RELEASE_USE_ITEM,
                mc.player.getBlockPos(), Direction.UP));
    }

    @EventHandler
    public void onNetworkTick(LbNetworkMovementTickEvent event) {
        if (!live() || event.getState() != LbEventState.PRE) return;

        if (mode.isSelected("Release")) {
            if (mc.player.isUsingItem()) {
                releasePacket();
            }

            if (mc.player.getItemUseTime() == 3) {
                mc.player.stopUsingItem();
                releasePacket();
            }
        } else {
            if (mc.player.getItemUseTime() <= 2 || mc.player.getItemUseTimeLeft() == 0) {
                releasePacket();
            }
        }
    }
}
