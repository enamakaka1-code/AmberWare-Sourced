package amberware.modules.impl.movement.speed.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.LbPriority;
import amberware.lb.LbSequence;
import amberware.lb.LbTimer;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerAfterJumpEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;

public class SpeedCustom extends SpeedBHopBase {
    static final class HorizontalModification extends ToggleGroup {
        private final SliderSettings horizontalAcceleration;
        private final SliderSettings horizontalJumpOffModifier;
        private final SliderSettings ticksToBoostOff;

        HorizontalModification(SpeedCustom mode) {
            super(mode.getModule(), mode, mode.n("Horizontal Modification"), "Changes your horizontal speed.", true);
            horizontalAcceleration = setting(new SliderSettings(mode.n("Horizontal Acceleration"), "Speeds you up by this much every tick while moving.")
                    .range(-0.1f, 0.2f).setValue(0f));
            horizontalJumpOffModifier = setting(new SliderSettings(mode.n("Horizontal Jump Off"), "Extra horizontal boost when you jump.")
                    .range(-0.5f, 1f).setValue(0f));
            ticksToBoostOff = setting(new SliderSettings(mode.n("Ticks To Boost Off"), "Ticks to wait after the jump before the jump boost.")
                    .range(0, 20).setValue(0));
        }

        @EventHandler
        public void onTick(LbGameTickEvent event) {
            if (!LbMove.moving()) return;
            float acceleration = horizontalAcceleration.getValue();
            if (acceleration != 0f) {
                mc.player.setVelocity(SpeedUtil.multiplyXZ(mc.player.getVelocity(), 1.0F + acceleration));
            }
        }

        @EventHandler
        public void onAfterJump(LbPlayerAfterJumpEvent event) {
            float modifier = horizontalJumpOffModifier.getValue();
            if (modifier == 0f) return;
            LbSequence.start(this, s -> {
                s.waitTicks(ticksToBoostOff.getInt());
                mc.player.setVelocity(SpeedUtil.multiplyXZ(mc.player.getVelocity(), 1.0F + modifier));
            });
        }
    }

    static final class VerticalModification extends ToggleGroup {
        private final SliderSettings jumpHeight;
        private final SliderSettings pullDown;
        private final SliderSettings pullDownDuringFall;

        VerticalModification(SpeedCustom mode) {
            super(mode.getModule(), mode, mode.n("Vertical Modification"), "Changes your jump height and fall speed.", true);
            jumpHeight = setting(new SliderSettings(mode.n("Jump Height"), "Upward speed of each jump (vanilla is 0.42).")
                    .range(0.0f, 3f).setValue(0.42f));
            pullDown = setting(new SliderSettings(mode.n("Pulldown"), "Pulls you down by this much every tick while moving.")
                    .range(0f, 1f).setValue(0f));
            pullDownDuringFall = setting(new SliderSettings(mode.n("Pull Down During Fall"), "Pull-down used while already falling.")
                    .range(0f, 1f).setValue(0f));
        }

        @EventHandler
        public void onTick(LbGameTickEvent event) {
            if (!LbMove.moving()) return;
            float pull = mc.player.getVelocity().y <= 0.0 ? pullDownDuringFall.getValue() : pullDown.getValue();
            SpeedUtil.addVelocityY(-pull);
        }

        @EventHandler
        public void onJump(LbPlayerJumpEvent event) {
            if (jumpHeight.getValue() != 0.42f) {
                event.setMotion(jumpHeight.getValue());
            }
        }
    }

    static final class Strafe extends ToggleGroup {
        private final SliderSettings strength;
        private final BooleanSetting customSpeed;
        private final SliderSettings speed;
        private final SliderSettings velocityTimeout;
        private final BooleanSetting strafeKnock;

        private volatile int ticksTimeout;

        Strafe(SpeedCustom mode) {
            super(mode.getModule(), mode, mode.n("Custom Strafe"), "Steers your speed towards where you walk.", true);
            strength = setting(new SliderSettings(mode.n("Custom Strafe Strength"), "How strongly your speed is turned to your walking direction.")
                    .range(0.1f, 1f).setValue(1f));
            customSpeed = setting(new BooleanSetting(mode.n("Custom Speed"), "Strafes with a fixed speed instead of your current one.")
                    .setValue(false));
            speed = setting(new SliderSettings(mode.n("Custom Strafe Speed"), "The fixed strafe speed.")
                    .range(0.1f, 10f).setValue(1f));
            velocityTimeout = setting(new SliderSettings(mode.n("Velocity Timeout"), "Ticks to stop strafing after you take knockback.")
                    .range(0, 20).setValue(0));
            strafeKnock = setting(new BooleanSetting(mode.n("Strafe Knock"), "Turns knockback towards your walking direction.")
                    .setValue(false));
        }

        @EventHandler
        public void onTick(LbGameTickEvent event) {
            if (ticksTimeout > 0) {
                ticksTimeout--;
                return;
            }
            if (!LbMove.moving()) return;

            if (customSpeed.isValue()) {
                mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), speed.getValue(), strength.getValue()));
            } else {
                var velocity = mc.player.getVelocity();
                mc.player.setVelocity(LbMove.withStrafe(velocity, velocity.horizontalLength(), strength.getValue()));
            }
        }

        @EventHandler
        public void onPacket(PacketEvent event) {
            if (event.isSend() || mc.player == null) return;
            if (!(event.getPacket() instanceof EntityVelocityUpdateS2CPacket packet) || packet.getEntityId() != mc.player.getId()) return;

            double velocityX = packet.getVelocity().x;
            double velocityZ = packet.getVelocity().z;
            ticksTimeout = velocityTimeout.getInt();

            if (strafeKnock.isValue()) {
                SpeedUtil.onGameThread(() -> {
                    if (!isActive()) return;
                    LbSequence.start(this, s -> {
                        s.waitTicks(1);
                        double speed = velocityX == 0.0 && velocityZ == 0.0 && SpeedUtil.isMovementYFallDamage(packet)
                                ? Math.max(LbMove.horizontalSpeed(), 0.2857671997172534)
                                : LbMove.horizontalSpeed();
                        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), speed));
                    });
                });
            }
        }
    }

    private final HorizontalModification horizontalModification = new HorizontalModification(this);
    private final VerticalModification verticalModification = new VerticalModification(this);
    private final SliderSettings timerSpeed = setting(new SliderSettings(n("Custom Timer Speed"), "Game speed while moving.")
            .range(0.1f, 10f).setValue(1f));
    private final Strafe strafe = new Strafe(this);

    public SpeedCustom(ModeGroup group) {
        super(group, "Custom");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        if (!LbMove.moving()) return;
        if (timerSpeed.getValue() != 1f) {
            LbTimer.request(timerSpeed.getValue(), LbPriority.IMPORTANT_FOR_USAGE_1, module);
        }
    }
}
