package amberware.modules.impl.movement.fly.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.events.impl.MouseRotationEvent;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbClickTickEvent;
import amberware.modules.impl.movement.fly.WindChargeBoost;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.util.input.SimInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;

import java.util.concurrent.ThreadLocalRandom;

public class FlySafe extends Mode {
    private final BooleanSetting holdJump = setting(new BooleanSetting("Safe Hold Jump",
            "Only bounces while you hold the jump key. Off: keeps bouncing on its own while Fly is on.").setValue(true));
    private final BooleanSetting catchFalls = setting(new BooleanSetting("Safe Catch Falls",
            "Throws a charge right above the ground when a fall would hurt (the burst cancels the fall damage).").setValue(true));
    private final BooleanSetting switchBack = setting(new BooleanSetting("Safe Switch Back",
            "Picks your old hotbar slot again when you stop bouncing.").setValue(true));

    private final WindChargeBoost boost = new WindChargeBoost();
    private boolean holding, wasOnGround;
    private int holdSince, jumpAt = -100, pressUntil = -100;
    private double launchY = Double.NaN;

    public FlySafe(ModeGroup group) {
        super(group, "Safe");
    }

    @Override
    public void enable() {
        boost.reset();
        holding = wasOnGround = false;
        jumpAt = pressUntil = -100;
        launchY = Double.NaN;
    }

    @Override
    public void disable() {
        boost.stop();
        holding = false;
    }

    @EventHandler
    public void onClickTick(LbClickTickEvent event) {
        boost.tick();
        ClientPlayerEntity player = mc.player;
        if (player == null) return;
        if (SimInput.botPlaying() || !player.isAlive() || mc.currentScreen != null) {
            boost.stop();
            holding = false;
            return;
        }
        int tick = boost.ticks();
        boolean onGround = player.isOnGround();
        if (onGround && !wasOnGround) launchY = Double.NaN;
        wasOnGround = onGround;

        boolean wanted = !holdJump.isValue() || mc.options.jumpKey.isPressed();
        int slot = boost.windSlot();
        if (slot >= 0) boost.chargesFound();
        else if (wanted) boost.warnNoCharges(module, "Safe mode bounces on wind charges (real flying gets you kicked). Put some in your hotbar.");
        if (!wanted || slot < 0 || !WindChargeBoost.canThrowHere(player)) {
            holding = false;
            boost.relax(switchBack.isValue());
            return;
        }

        boost.lookDown();
        if (onGround) {
            if (!boost.charged(slot)) {
                holding = false;
                return;
            }
            if (!holding) {
                holding = true;
                holdSince = tick;
            }
            if (boost.throwNow(slot)) {
                holding = false;
                launchY = player.getY();
                jumpAt = tick + 1 + ThreadLocalRandom.current().nextInt(2);
                pressUntil = jumpAt + 1 + ThreadLocalRandom.current().nextInt(3);
            } else if (tick - holdSince > 10) {
                holding = false;
                jumpAt = tick;
                pressUntil = tick + 2;
            }
            return;
        }

        holding = false;
        if (catchFalls.isValue() && player.getVelocity().y < -0.2 && boost.charged(slot)) {
            double feet = WindChargeBoost.feetAboveGround(player);
            double fall = -player.getVelocity().y;
            boolean beforeLanding = feet > 1.1 * fall + 0.3;
            boolean reaches = feet <= 2.0 + 1.2 * fall;
            if (beforeLanding && reaches && fallWouldHurt(player, feet) && boost.throwNow(slot)) {
                launchY = player.getY() - feet + 1.0;
            }
        }
    }

    private boolean fallWouldHurt(ClientPlayerEntity player, double feet) {
        double drop = player.fallDistance + feet;
        if (!Double.isNaN(launchY)) drop = Math.min(drop, launchY - (player.getY() - feet));
        return drop > 3.5;
    }

    @EventHandler
    public void onInput(InputEvent event) {
        if (mc.player == null || SimInput.botPlaying()) return;
        int tick = boost.ticks();
        PlayerInput in = event.getInput();
        boolean jump = in.jump();
        if (holding || tick < jumpAt) jump = false;
        if (tick >= jumpAt && tick < pressUntil) jump = true;
        if (jump != in.jump()) {
            event.setDirectional(in.forward(), in.backward(), in.left(), in.right(), in.sneak(), in.sprint(), jump);
        }
    }

    @EventHandler
    public void onMouseRotation(MouseRotationEvent event) {
        if (SimInput.botPlaying()) return;
        boost.onMouse(event);
    }
}
