package amberware.modules.impl.movement.longjump.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.LbNet;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.longjump.LongJump;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Vec3d;

public class VulcanLongJump extends Mode {
    private static final double[] JUMPING_SEQUENCE = {
            0.41999998688698,
            0.7531999805212,
            1.00133597911214,
            1.16610926093821,
            1.24918707874468,
            1.25220334025373,
            1.17675927506424,
            1.02442408821369,
            0.79673560066871,
            0.49520087700593,
            0.1212968405392,
            0.0
    };

    private final LongJump longJump;

    private volatile boolean receivedSetback = false;
    private boolean started = false;

    public VulcanLongJump(LongJump longJump, ModeGroup group) {
        super(group, "Vulcan289");
        this.longJump = longJump;
    }

    @Override
    public void enable() {
        receivedSetback = false;
        started = false;
        longJump.jumped = false;
        longJump.boosted = false;
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        ClientPlayerEntity player = mc.player;

        if (started) {
            if (receivedSetback) {
                setVelocityY(player, 1.0);
                player.setPosition(player.getX(), player.getY() + 8, player.getZ());
                player.setVelocity(LbMove.withStrafe(player.getVelocity(), 4.2, 1.0));
                receivedSetback = false;
            }

            switch (player.hurtTime) {
                case 10 -> player.setPosition(player.getX(), player.getY() - 0.5, player.getZ());
                case 5 -> {
                    player.setPosition(player.getX(), player.getY() + 8, player.getZ());
                    player.setVelocity(LbMove.withStrafe(player.getVelocity(), 0.3, 1.0));
                    started = false;
                    longJump.jumped = true;
                    longJump.boosted = true;
                }
                default -> {
                }
            }
        }

        Vec3d v = player.getVelocity();
        player.setVelocity(v.x, player.age % 2 == 0 ? -0.0971 : -0.148, v.z);

        boolean didLongJump = longJump.autoDisable.isValue() && longJump.jumped;

        if (player.isOnGround() && !receivedSetback && player.hurtTime == 0 && !didLongJump) {
            for (int i = 0; i < 3; i++) {
                for (double position : JUMPING_SEQUENCE) {
                    LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(
                            player.getX(),
                            player.getY() + position,
                            player.getZ(),
                            false,
                            false
                    ));
                }
            }

            started = true;
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!event.isSend() && event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            receivedSetback = true;
        }
    }

    private static void setVelocityY(ClientPlayerEntity player, double y) {
        Vec3d v = player.getVelocity();
        player.setVelocity(v.x, y, v.z);
    }
}
