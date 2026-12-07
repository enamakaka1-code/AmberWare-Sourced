package amberware.modules.impl.movement.speed.modes.watchdog;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedBHopBase;
import amberware.modules.module.setting.implement.BooleanSetting;

public class SpeedHypixelLowHop extends SpeedBHopBase {
    public static volatile boolean shouldStrafe = false;

    private final BooleanSetting glide = setting(new BooleanSetting(n("Glide"), "Briefly stops falling just above the ground.")
            .setValue(false));

    public SpeedHypixelLowHop(ModeGroup group) {
        super(group, "HypixelLowHop");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        var player = mc.player;
        shouldStrafe = false;

        if (player.isOnGround()) {
            player.setVelocity(LbMove.withStrafe(player.getVelocity()));
            shouldStrafe = true;
            return;
        }

        switch (LbMove.airTicks()) {
            case 1 -> {
                player.setVelocity(LbMove.withStrafe(player.getVelocity()));
                shouldStrafe = true;
                SpeedUtil.addVelocityY(0.0568);
            }
            case 3 -> {
                player.setVelocity(player.getVelocity().multiply(0.95, 1.0, 0.95));
                SpeedUtil.addVelocityY(-0.13);
            }
            case 4 -> SpeedUtil.addVelocityY(-0.2);
            case 7 -> {
                if (glide.isValue() && isGroundExempt()) SpeedUtil.setVelocityY(0.0);
            }
            default -> {
            }
        }

        if (isGroundExempt()) {
            player.setVelocity(LbMove.withStrafe(player.getVelocity()));
        }

        if (player.hurtTime == 9) {
            player.setVelocity(LbMove.withStrafe(player.getVelocity(), Math.max(LbMove.horizontalSpeed(), 0.281)));
        }

        if (SpeedUtil.speedAmplifier() == 2) {
            switch (LbMove.airTicks()) {
                case 1, 2, 5, 6, 8 -> player.setVelocity(player.getVelocity().multiply(1.2, 1.0, 1.2));
                default -> {
                }
            }
        }
    }

    @EventHandler
    public void onJump(LbPlayerJumpEvent event) {
        double atLeast = 0.247 + 0.15 * SpeedUtil.speedAmplifier();
        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), Math.max(LbMove.horizontalSpeed(), atLeast)));
        shouldStrafe = true;
    }

    private boolean isGroundExempt() {
        return SpeedUtil.anyBlockCollision(mc.player.getBoundingBox().offset(0.0, -0.66, 0.0)) && mc.player.getVelocity().y < 0;
    }
}
