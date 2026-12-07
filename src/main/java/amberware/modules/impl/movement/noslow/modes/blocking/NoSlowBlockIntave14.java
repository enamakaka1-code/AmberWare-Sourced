package amberware.modules.impl.movement.noslow.modes.blocking;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.LbNet;
import amberware.lb.ModeGroup;
import amberware.modules.impl.movement.noslow.NoSlowMode;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Vec3d;

import java.util.function.BooleanSupplier;

public class NoSlowBlockIntave14 extends NoSlowMode {
    private boolean sending;

    public NoSlowBlockIntave14(ModeGroup group, BooleanSupplier gate) {
        super(group, "Intave14", gate);
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (sending || !event.isSend() || !live()) return;

        if (event.getPacket() instanceof PlayerInteractBlockC2SPacket packet) {
            if (mc.player.isUsingItem() && LbMove.moving()) {
                BlockHitResult hit = packet.getBlockHitResult();
                sending = true;
                try {
                    LbNet.send(new PlayerInteractBlockC2SPacket(packet.getHand(), new BlockHitResult(
                            Vec3d.ofCenter(hit.getBlockPos()),
                            hit.getSide(),
                            hit.getBlockPos(),
                            hit.isInsideBlock()
                    ), packet.getSequence()));
                } finally {
                    sending = false;
                }
            }
        }
    }
}
