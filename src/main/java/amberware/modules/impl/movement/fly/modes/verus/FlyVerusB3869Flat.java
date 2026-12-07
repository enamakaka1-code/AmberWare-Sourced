package amberware.modules.impl.movement.fly.modes.verus;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbBlink;
import amberware.lb.LbNet;
import amberware.lb.LbPriority;
import amberware.lb.LbTimer;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.lb.event.LbBlockShapeEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.FluidBlock;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.shape.VoxelShapes;

public class FlyVerusB3869Flat extends Mode {
    private final SliderSettings timer = setting(new SliderSettings("Verus Timer",
            "Game speed while flying.").range(1f, 20f).setValue(5f));

    public FlyVerusB3869Flat(ModeGroup group) {
        super(group, "VerusB3896Flat");
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.isSend() && event.getPacket() instanceof PlayerMoveC2SPacket packet) {
            FlyUtil.setOnGround(packet, true);
        }
    }

    @EventHandler
    public void onBlockShape(LbBlockShapeEvent event) {
        if (mc.player == null) return;
        if (!(event.getState().getBlock() instanceof FluidBlock) && event.getPos().getY() < mc.player.getY()) {
            event.setShape(VoxelShapes.fullCube());
        }
    }

    @EventHandler
    public void onJump(LbPlayerJumpEvent event) {
        event.cancel();
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        LbTimer.request(timer.getValue(), LbPriority.IMPORTANT_FOR_USAGE_1, module, 1);
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        if (event.isOutgoing()) {
            event.setAction(LbBlink.Action.QUEUE);
        }
    }

    @Override
    public void disable() {
        if (mc.player == null) return;
        mc.player.setVelocity(0.0, mc.player.getVelocity().y, 0.0);

        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(mc.player.getX(), mc.player.getY() - 0.5, mc.player.getZ(),
                false, mc.player.horizontalCollision));
    }
}
