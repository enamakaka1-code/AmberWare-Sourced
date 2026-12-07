package amberware.modules.impl.movement.speed.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.lb.ModeGroup;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.util.input.SimInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;

import java.util.concurrent.ThreadLocalRandom;

public class SpeedSafe extends SpeedMode {
    private final BooleanSetting sprint = setting(new BooleanSetting(n("Safe Sprint"),
            "Holds your sprint key while you walk forward, so every hop is a sprint-jump.").setValue(true));

    private boolean wasOnGround;
    private int landedTick, pressedTick = -100, pressDelay, pressLength;

    public SpeedSafe(ModeGroup group) {
        super(group, "Safe");
    }

    @Override
    public void enable() {
        wasOnGround = false;
        pressedTick = -100;
    }

    @EventHandler
    public void onInput(InputEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || SimInput.botPlaying()) return;

        int tick = player.age;
        PlayerInput in = event.getInput();
        boolean forward = in.forward() && !in.backward();
        boolean sprintKey = in.sprint() || sprint.isValue() && forward && !in.sneak();
        boolean jump = in.jump();
        boolean onGround = player.isOnGround();

        if (forward && canHop(player, in)) {
            if (onGround) {
                if (!wasOnGround) {
                    landedTick = tick;
                    pressDelay = pickDelay();
                }
                if (player.isSprinting() && tick - landedTick >= pressDelay && tick - pressedTick > pressLength
                        && !speed().doOptimizationsPreventJump()) {
                    jump = true;
                    pressedTick = tick;
                    pressLength = 2 + ThreadLocalRandom.current().nextInt(4);
                }
            } else if (tick - pressedTick < pressLength) {
                jump = true;
            }
        }
        wasOnGround = onGround;

        if (jump != in.jump() || sprintKey != in.sprint()) {
            event.setDirectional(in.forward(), in.backward(), in.left(), in.right(), in.sneak(), sprintKey, jump);
        }
    }

    private static int pickDelay() {
        float r = ThreadLocalRandom.current().nextFloat();
        return r < 0.7f ? 0 : r < 0.95f ? 1 : 2;
    }

    private static boolean canHop(ClientPlayerEntity player, PlayerInput in) {
        return !in.sneak() && !player.isTouchingWater() && !player.isInLava() && !player.isClimbing()
                && !player.hasVehicle() && !player.isGliding() && !player.getAbilities().flying;
    }
}
