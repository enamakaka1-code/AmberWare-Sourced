package amberware.modules.impl.movement.speed.modes.blocksmc;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.PacketEvent;
import amberware.lb.DirectionalInput;
import amberware.lb.LbModules;
import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbSprintEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedMode;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;

public class SpeedBlocksMC extends SpeedMode {
    private final BooleanSetting roundStrafeYaw = setting(new BooleanSetting(n("Round Strafe Yaw"), "Rounds the strafe direction to 45 degree steps.")
            .setValue(false));

    private int state = 0;
    private volatile int flagDelay = 0;

    public SpeedBlocksMC(ModeGroup group) {
        super(group, "BlocksMC");
    }

    @Override
    public void enable() {
        state = 0;
    }

    @Override
    public void disable() {
        if (mc.player != null && turnedOff()) LbMove.stopXZVelocity();
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        var player = mc.player;
        if (LbModules.scaffoldRunning() && mc.options.jumpKey.isPressed()) {
            state = 0;
            return;
        }

        if (player.isOnGround()) {
            state = 1;
            if (LbModules.scaffoldRunning()) state = 2;
        }

        double speed = 0.06 + (player.isOnGround() ? 0.12 : 0.21) + player.getVelocity().y / 20;

        if (SpeedUtil.speedAmplifier() == 1) speed += 0.1;

        if (flagDelay > 0) {
            flagDelay--;
            for (int i = 0; i < flagDelay; i++) speed -= 0.007;
        }

        switch (state) {
            case 1 -> {
                if (LbMove.airTicks() == 4) SpeedUtil.setVelocityY(-0.09800000190734863);
            }
            case 2 -> {
                switch (LbMove.airTicks()) {
                    case 1 -> SpeedUtil.addVelocityY(0.0568);
                    case 3 -> SpeedUtil.addVelocityY(-0.13);
                    case 4 -> SpeedUtil.addVelocityY(-0.2);
                    default -> {
                    }
                }
            }
            default -> {
            }
        }

        DirectionalInput input = DirectionalInput.of(player.input);
        float yaw = LbMove.movementDirection(player.getYaw(), input);
        if (roundStrafeYaw.isValue()) yaw = (float) Math.rint(yaw / 45f) * 45f;

        if (!player.isOnGround() && state != 0) {
            player.setVelocity(LbMove.withStrafe(player.getVelocity(), speed, 1.0, input, yaw));
        }
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (event.getDirectionalInput().isMoving() && state != 0) event.setJump(true);
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.getPacket() instanceof PlayerPositionLookS2CPacket) flagDelay = 20;
    }

    @EventHandler(Priority.LOW)
    public void onSprint(LbSprintEvent event) {
        if (!event.getDirectionalInput().isMoving()) return;
        if (event.getSource() == LbSprintEvent.Source.MOVEMENT_TICK || event.getSource() == LbSprintEvent.Source.INPUT) {
            event.setSprint(true);
        }
    }
}
