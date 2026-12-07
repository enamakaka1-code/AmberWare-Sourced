package amberware.modules.impl.movement.speed.modes.ncp;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.LbPriority;
import amberware.lb.LbTimer;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedBHopBase;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;

public class SpeedNCP extends SpeedBHopBase {
    private static final double SPEED_CONSTANT = 0.199999999;
    private static final double GROUND_CONSTANT = 0.281;
    private static final double AIR_CONSTANT = 0.2;
    private static final double BOOST_CONSTANT = 0.00718;

    static final class PullDown extends ToggleGroup {
        private final SliderSettings motionMultiplier;
        private final SliderSettings onTick;
        private final BooleanSetting onHurt;
        private int ticksInAir = 0;

        PullDown(SpeedNCP mode) {
            super(mode.getModule(), mode, mode.n("NCP Pull Down"), "Pulls you back down during each jump.", true);
            motionMultiplier = setting(new SliderSettings(mode.n("Motion Multiplier"), "How hard you get pulled down.")
                    .range(0.01f, 10f).setValue(1f));
            onTick = setting(new SliderSettings(mode.n("On Tick"), "Air tick on which you get pulled down.")
                    .range(1, 9).setValue(5));
            onHurt = setting(new BooleanSetting(mode.n("On Hurt"), "Also pulls you down after taking damage.")
                    .setValue(true));
        }

        @EventHandler
        public void onTick(LbGameTickEvent event) {
            var player = mc.player;
            if (player.isOnGround()) {
                ticksInAir = 0;
                return;
            }
            ticksInAir++;
            if (ticksInAir == onTick.getInt()) {
                player.setVelocity(LbMove.withStrafe(player.getVelocity()));
                SpeedUtil.addVelocityY(-(0.1523351824467155 * motionMultiplier.getValue()));
            }

            if (onHurt.isValue() && player.hurtTime >= 5 && player.getVelocity().y >= 0) {
                SpeedUtil.addVelocityY(-0.1);
            }
        }
    }

    static final class Boost extends ToggleGroup {
        private final SliderSettings initialBoostMultiplier;

        Boost(SpeedNCP mode) {
            super(mode.getModule(), mode, mode.n("NCP Boost"), "Slightly speeds you up every tick while moving.", true);
            initialBoostMultiplier = setting(new SliderSettings(mode.n("Initial Boost Multiplier"), "How strong the boost is.")
                    .range(0.01f, 10f).setValue(1f));
        }

        @EventHandler
        public void onTick(LbGameTickEvent event) {
            if (LbMove.moving()) {
                mc.player.setVelocity(SpeedUtil.multiplyXZ(mc.player.getVelocity(), 1f + (BOOST_CONSTANT * initialBoostMultiplier.getValue())));
            }
        }
    }

    private final PullDown pullDown = new PullDown(this);
    private final Boost boost = new Boost(this);
    private final BooleanSetting timerBoost = setting(new BooleanSetting(n("NCP Timer"), "Runs the game slightly faster.")
            .setValue(true));
    private final BooleanSetting damageBoost = setting(new BooleanSetting(n("Damage Boost"), "Speeds you up when you take damage.")
            .setValue(true));
    private final BooleanSetting shouldLowHop = setting(new BooleanSetting(n("Low Hop"), "Jumps a little lower.")
            .setValue(true));
    private final BooleanSetting shouldStrafeInAir = setting(new BooleanSetting(n("Air Strafe"), "Also steers your speed in the air.")
            .setValue(true));

    public SpeedNCP(ModeGroup group) {
        super(group, "NCP");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        var player = mc.player;
        int speedMultiplier = SpeedUtil.speedAmplifier();

        if (LbMove.moving()) {
            if (player.isOnGround()) {
                double groundMin = GROUND_CONSTANT + SPEED_CONSTANT * speedMultiplier;
                player.setVelocity(LbMove.withStrafe(player.getVelocity(), Math.max(LbMove.horizontalSpeed(), groundMin)));
            } else if (shouldStrafeInAir.isValue()) {
                double airMin = AIR_CONSTANT + SPEED_CONSTANT * speedMultiplier;
                player.setVelocity(LbMove.withStrafe(player.getVelocity(), Math.max(LbMove.horizontalSpeed(), airMin), 0.7));
            }
        }

        if (timerBoost.isValue()) {
            LbTimer.request(1.08f, LbPriority.IMPORTANT_FOR_USAGE_1, module);
        }

        if (player.hurtTime >= 1 && damageBoost.isValue()) {
            player.setVelocity(LbMove.withStrafe(player.getVelocity(), Math.max(LbMove.horizontalSpeed(), 0.5)));
        }
    }

    @EventHandler
    public void onJump(LbPlayerJumpEvent event) {
        if (shouldLowHop.isValue()) event.setMotion(0.4f);
    }
}
