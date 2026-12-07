package amberware.modules.impl.movement.fly.modes.vulcan;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbNet;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlockShapeEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.lb.event.LbPlayerTickEvent;
import amberware.modules.impl.movement.fly.Fly;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;

public class FlyVulcan286 extends Mode {
    private volatile PlayerPositionLookS2CPacket packet;
    private volatile int flags = 0;
    private volatile boolean wait = false;

    public FlyVulcan286(ModeGroup group) {
        super(group, "Vulcan286-113");
    }

    @Override
    public void enable() {
        packet = null;
        wait = false;
        flags = 0;
        getModule().chat("Fly anywhere where you want to go in ghost mode. When you are ready, press your use button, "
                + "jump up and walk anywhere and you will be setback to wherever you moved.");

        LbNet.send(new PlayerMoveC2SPacket.Full(mc.player.getX(), mc.player.getY() - 0.1, mc.player.getZ(),
                mc.player.getYaw(), mc.player.getPitch(), mc.player.isOnGround(), mc.player.horizontalCollision));
    }

    @Override
    public void disable() {
        PlayerPositionLookS2CPacket held = packet;
        packet = null;
        if (held != null && mc.player != null) {
            LbNet.handlePacket(held);
        }
    }

    @EventHandler
    public void onPlayerTick(LbPlayerTickEvent event) {
        if (mc.options.useKey.isPressed()) {
            PlayerPositionLookS2CPacket held = packet;
            if (held != null) {
                LbNet.handlePacket(held);
            }
            packet = null;
            wait = true;
        }
    }

    @EventHandler
    public void onPlayerMove(LbPlayerMoveEvent event) {
        if (!mc.world.getBlockState(mc.player.getBlockPos().down()).isAir() && wait) {
            Vec3d movement = event.getMovement();
            event.setMovement(new Vec3d(0.0, movement.y, 0.0));
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!event.isSend() && event.getPacket() instanceof PlayerPositionLookS2CPacket position) {
            flags++;
            if (flags == 1) {
                packet = position;
                event.cancel();
            } else {
                ((Fly) module).disableFly();
            }
        }
    }

    @EventHandler
    public void onBlockShape(LbBlockShapeEvent event) {
        if (mc.player == null) return;
        if (event.getPos().equals(mc.player.getBlockPos().down()) && !mc.player.isSneaking()) {
            event.setShape(VoxelShapes.fullCube());
        } else if (!wait) {
            event.setShape(VoxelShapes.empty());
        }
    }
}
