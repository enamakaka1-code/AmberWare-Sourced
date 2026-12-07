package amberware.modules.impl.movement.longjump.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.events.impl.MouseRotationEvent;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbClickTickEvent;
import amberware.modules.impl.movement.fly.WindChargeBoost;
import amberware.modules.impl.movement.longjump.LongJump;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.util.input.SimInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

public class SafeLongJump extends Mode {
    private final LongJump longJump;

    private final BooleanSetting edgeJump = setting(new BooleanSetting("Safe Edge Jump",
            "Presses jump right before you run off a block edge while sprinting (the furthest a sprint-jump goes).")
            .setValue(true));
    private final BooleanSetting windBoost = setting(new BooleanSetting("Safe Wind Boost",
            "When you jump while sprinting, first throws a wind charge from your hotbar at your feet: much longer jumps. "
                    + "Jump a block or two before a gap, the charge needs ground to burst on.").setValue(true));

    private final WindChargeBoost boost = new WindChargeBoost();
    private boolean launching, holding;
    private int startTick, jumpAt = -100, pressUntil = -100;
    private double edgeLead = 1.2;

    public SafeLongJump(LongJump longJump, ModeGroup group) {
        super(group, "Safe");
        this.longJump = longJump;
    }

    @Override
    public void enable() {
        boost.reset();
        launching = holding = false;
        jumpAt = pressUntil = -100;
        longJump.boosted = false;
    }

    @Override
    public void disable() {
        boost.stop();
        launching = holding = false;
    }

    @EventHandler
    public void onClickTick(LbClickTickEvent event) {
        boost.tick();
        ClientPlayerEntity player = mc.player;
        if (player == null) return;
        if (SimInput.botPlaying() || !player.isAlive() || mc.currentScreen != null) {
            boost.stop();
            launching = holding = false;
            return;
        }
        int tick = boost.ticks();
        int slot = boost.windSlot();
        if (slot >= 0) boost.chargesFound();

        boolean wantsJump = mc.options.jumpKey.isPressed() || longJump.autoJumpEnabled();
        boolean running = player.isOnGround() && player.isSprinting() && !player.isSneaking();
        if (!launching && windBoost.isValue() && wantsJump && running && WindChargeBoost.canThrowHere(player)) {
            if (slot < 0) {
                boost.warnNoCharges(module, "Safe mode only times your jumps at the edge; wind charges in your hotbar make them much longer.");
            } else if (boost.charged(slot)) {
                launching = true;
                holding = true;
                startTick = tick;
                boost.lookDown();
            }
        }
        if (!launching) {
            boost.relax(true);
            return;
        }

        if (!player.isOnGround()) holding = false;
        boolean reaches = player.isOnGround() || WindChargeBoost.feetAboveGround(player) <= 2.0;
        if (reaches && boost.throwNow(slot)) {
            launching = false;
            longJump.boosted = true;
            if (holding) {
                holding = false;
                jumpAt = tick + 1 + ThreadLocalRandom.current().nextInt(2);
                pressUntil = jumpAt + 1 + ThreadLocalRandom.current().nextInt(3);
            }
        } else if (!reaches || tick - startTick > 12) {
            launching = false;
            if (holding) {
                holding = false;
                jumpAt = tick;
                pressUntil = tick + 2;
            }
        }
    }

    @EventHandler
    public void onInput(InputEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || SimInput.botPlaying()) return;
        int tick = boost.ticks();
        PlayerInput in = event.getInput();
        boolean jump = in.jump();
        boolean sprinting = player.isOnGround() && player.isSprinting() && in.forward() && !in.backward() && !in.sneak();

        if (holding || tick < jumpAt) jump = false;
        if (tick >= jumpAt && tick < pressUntil) jump = true;
        if (sprinting && longJump.autoJumpEnabled() && !holding) jump = true;
        if (sprinting && edgeJump.isValue() && atEdge(player)) {
            holding = false;
            jump = true;
            jumpAt = tick;
            pressUntil = tick + 1 + ThreadLocalRandom.current().nextInt(3);
            edgeLead = 1.05 + ThreadLocalRandom.current().nextDouble() * 0.5;
            longJump.boosted = true;
        }

        if (jump != in.jump()) {
            event.setDirectional(in.forward(), in.backward(), in.left(), in.right(), in.sneak(), in.sprint(), jump);
        }
    }

    @EventHandler
    public void onMouseRotation(MouseRotationEvent event) {
        if (SimInput.botPlaying()) return;
        boost.onMouse(event);
    }

    private boolean atEdge(ClientPlayerEntity player) {
        Vec3d v = player.getVelocity();
        double speed = Math.hypot(v.x, v.z);
        if (speed < 0.03) return false;
        double ahead = (speed + 0.13) * edgeLead;
        double dx = v.x / speed * ahead, dz = v.z / speed * ahead;
        Box box = player.getBoundingBox();
        Box below = new Box(box.minX + dx, box.minY - 0.55, box.minZ + dz, box.maxX + dx, box.minY - 0.01, box.maxZ + dz);
        return player.getEntityWorld().isSpaceEmpty(player, below);
    }
}
