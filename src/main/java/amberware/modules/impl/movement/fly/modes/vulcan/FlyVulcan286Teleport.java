package amberware.modules.impl.movement.fly.modes.vulcan;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbNet;
import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.impl.movement.fly.FlyUtil;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Vec3d;

public class FlyVulcan286Teleport extends Mode {
    private volatile boolean jumping = false;
    private volatile boolean flagged = false;

    private LbSequence loop;

    public FlyVulcan286Teleport(ModeGroup group) {
        super(group, "Vulcan286-Teleport-18");
    }

    @Override
    public void enable() {
        loop = null;
    }

    @Override
    public void disable() {
        jumping = false;
        flagged = false;
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (loop == null || loop.isDone()) loop = LbSequence.start(this, this::tick);
    }

    private void tick(LbSequence s) {
        jumping = true;

        for (int i = 0; i < 3; i++) {
            mc.player.jump();
            FlyUtil.tickUntil(s, () -> !mc.player.isOnGround());
            FlyUtil.tickUntil(s, () -> mc.player.isOnGround());
        }

        jumping = false;
        FlyUtil.tickUntil(s, () -> mc.player.hurtTime > 0);

        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(mc.player.getX(), mc.player.getY() - 0.1, mc.player.getZ(),
                mc.player.isOnGround(), mc.player.horizontalCollision));

        FlyUtil.tickUntil(s, () -> flagged);

        Vec3d vector = Vec3d.fromPolar(0f, mc.player.getYaw()).normalize();
        for (int i = 0; i < 3; i++) {
            mc.player.setPosition(mc.player.getX() + vector.x * 9, mc.player.getY(), mc.player.getZ() + vector.z * 9);
            LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                    mc.player.isOnGround(), mc.player.horizontalCollision));
        }

        ((Fly) module).disableFly();
    }

    @EventHandler
    public void onPlayerMove(LbPlayerMoveEvent event) {
        if (jumping) {
            Vec3d movement = event.getMovement();
            event.setMovement(new Vec3d(0.0, movement.y, 0.0));
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.isSend() && event.getPacket() instanceof PlayerMoveC2SPacket packet) {
            if (jumping) {
                FlyUtil.setOnGround(packet, false);
            }
        }
        if (!event.isSend() && event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            flagged = true;
        }
    }
}
