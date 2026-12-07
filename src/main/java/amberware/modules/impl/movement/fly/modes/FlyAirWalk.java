package amberware.modules.impl.movement.fly.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlockShapeEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.block.FluidBlock;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.shape.VoxelShapes;

public class FlyAirWalk extends Mode {
    private final BooleanSetting onGround = setting(new BooleanSetting("AirWalk On Ground",
            "Tells the server you are on the ground.").setValue(true));

    public FlyAirWalk(ModeGroup group) {
        super(group, "AirWalk");
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.isSend() && event.getPacket() instanceof PlayerMoveC2SPacket packet) {
            FlyUtil.setOnGround(packet, onGround.isValue());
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
}
