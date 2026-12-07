package amberware.modules.impl.movement.noslow.modes.shared;

import amberware.lb.LbSequence;
import amberware.lb.ModeGroup;
import amberware.modules.impl.movement.noslow.NoSlowMode;
import amberware.modules.impl.movement.noslow.NoSlowUtil;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;

import java.util.function.BooleanSupplier;

public class NoSlowSharedGrim2371 extends NoSlowMode {
    private static volatile boolean shouldPreventNoSlow;

    public NoSlowSharedGrim2371(ModeGroup group, BooleanSupplier gate) {
        super(group, "Grim2371", gate);
    }

    public static boolean shouldPreventNoSlow() {
        return shouldPreventNoSlow;
    }

    @Override
    public void enable() {
        LbSequence.start(this, s -> {
            while (true) {
                boolean stillUsing = true;
                for (int i = 0; i < 2 && stillUsing; i++) {
                    s.waitTicks(1);
                    shouldPreventNoSlow = false;
                    stillUsing = live();
                    if (stillUsing) {
                        NoSlowUtil.sendSequenced(sequence -> new PlayerInteractItemC2SPacket(
                                mc.player.getActiveHand(), sequence, mc.player.getYaw(), mc.player.getPitch()));
                    }
                }

                if (stillUsing) shouldPreventNoSlow = true;
            }
        });
    }

    @Override
    public void disable() {
        shouldPreventNoSlow = false;
    }
}
