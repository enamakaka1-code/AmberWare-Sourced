package amberware.modules.impl.movement.highjump;

import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.events.impl.MouseRotationEvent;
import amberware.lb.LbModule;
import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbClickTickEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.modules.impl.movement.fly.WindChargeBoost;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.input.SimInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

public class HighJump extends LbModule {
    private final ModeGroup modes = new ModeGroup(this, "Mode", "How the higher jump is done.", "Safe");
    private final Safe safe = new Safe(modes);
    private final Vanilla vanilla = new Vanilla(this, modes);
    private final Vulcan vulcan = new Vulcan(this, modes);

    final SliderSettings motion = new SliderSettings("Motion", "Upward speed of your jump.").range(0.2f, 10f).setValue(0.8f)
            .visible(() -> !modes.is("Safe"));

    public HighJump() {
        super("HighJump", "Lets you jump higher", ModuleCategory.MOVEMENT);
        settings(motion);
    }

    private static void setVelocityY(ClientPlayerEntity player, double y) {
        if (player == null) return;
        Vec3d v = player.getVelocity();
        player.setVelocity(v.x, y, v.z);
    }

    static final class Safe extends Mode {
        private final BooleanSetting throwFirst = setting(new BooleanSetting("Safe Throw First",
                "Holds your jump for the moment it takes to look down and throw, so jump and burst add up (much higher). "
                        + "Off: you jump at once and it throws on the way up.").setValue(true));

        private final WindChargeBoost boost = new WindChargeBoost();
        private boolean launching, holding;
        private int startTick, jumpAt = -100, pressUntil = -100;

        Safe(ModeGroup group) {
            super(group, "Safe");
        }

        @Override
        public void enable() {
            boost.reset();
            launching = holding = false;
            jumpAt = pressUntil = -100;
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

            if (!launching && mc.options.jumpKey.isPressed() && player.isOnGround() && WindChargeBoost.canThrowHere(player)) {
                if (slot < 0) {
                    boost.warnNoCharges(module, "Safe mode jumps higher with a wind charge at your feet. Put some in your hotbar.");
                } else if (boost.charged(slot)) {
                    launching = true;
                    holding = throwFirst.isValue();
                    startTick = tick;
                    boost.lookDown();
                }
            }
            if (!launching) {
                boost.relax(true);
                return;
            }

            boolean reaches = holding || WindChargeBoost.feetAboveGround(player) <= 2.0;
            if (reaches && boost.throwNow(slot)) {
                launching = false;
                if (holding) {
                    holding = false;
                    jumpAt = tick + 1 + ThreadLocalRandom.current().nextInt(2);
                    pressUntil = jumpAt + 1 + ThreadLocalRandom.current().nextInt(3);
                }
            } else if (tick - startTick > 12 || !holding && tick - startTick > 3 && player.isOnGround()) {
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

    static final class Vanilla extends Mode {
        private final HighJump highJump;

        Vanilla(HighJump highJump, ModeGroup group) {
            super(group, "Vanilla");
            this.highJump = highJump;
        }

        @EventHandler
        public void onJump(LbPlayerJumpEvent event) {
            event.setMotion(highJump.motion.getValue());
        }
    }

    static final class Vulcan extends Mode {
        private final HighJump highJump;

        private final BooleanSetting glide = setting(new BooleanSetting("Glide", "Glides down slowly after the jump.").setValue(false));

        private boolean shouldGlide = false;

        Vulcan(HighJump highJump, ModeGroup group) {
            super(group, "Vulcan");
            this.highJump = highJump;
        }

        @EventHandler
        public void onTick(LbGameTickEvent event) {
            if (glide.isValue() && shouldGlide) {
                ClientPlayerEntity player = mc.player;
                if (player.isOnGround()) {
                    shouldGlide = false;
                    return;
                }
                if (player.fallDistance > 0) {
                    if (player.age % 2 == 0) {
                        setVelocityY(player, -0.155);
                    }
                } else {
                    setVelocityY(player, -0.1);
                }
            }
        }

        @EventHandler
        public void onJump(LbPlayerJumpEvent event) {
            event.setMotion(highJump.motion.getValue());
            LbSequence.start(this, s -> {
                s.waitTicks(100);
                setVelocityY(mc.player, 0.0);
                shouldGlide = true;
            });
        }
    }
}
