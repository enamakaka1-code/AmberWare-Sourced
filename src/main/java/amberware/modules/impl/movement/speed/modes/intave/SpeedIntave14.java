package amberware.modules.impl.movement.speed.modes.intave;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedBHopBase;
import amberware.modules.module.setting.implement.SliderSettings;

public class SpeedIntave14 extends SpeedBHopBase {
    private static final double BOOST_CONSTANT = 0.003;

    static final class Strafe extends ToggleGroup {
        private final SliderSettings strength;

        Strafe(SpeedIntave14 mode) {
            super(mode.getModule(), mode, mode.n("Intave Strafe"), "Steers your speed towards where you walk on landing.", true);
            strength = setting(new SliderSettings(mode.n("Intave Strafe Strength"), "How strongly your speed is turned to your walking direction.")
                    .range(0.01f, 0.27f).setValue(0.27f));
        }

        @EventHandler
        public void onTick(LbGameTickEvent event) {
            var player = mc.player;
            if (player.isSprinting() && (player.isOnGround() || LbMove.airTicks() == 11)) {
                var velocity = player.getVelocity();
                player.setVelocity(LbMove.withStrafe(velocity, velocity.horizontalLength(), strength.getValue()));
            }
        }
    }

    static final class AirBoost extends ToggleGroup {
        AirBoost(SpeedIntave14 mode) {
            super(mode.getModule(), mode, mode.n("Air Boost"), "Slightly speeds you up while going up.", true);
        }

        @EventHandler
        public void onTick(LbGameTickEvent event) {
            var player = mc.player;
            if (player.getVelocity().y > 0.003 && player.isSprinting()) {
                player.setVelocity(SpeedUtil.multiplyXZ(player.getVelocity(), 1f + (BOOST_CONSTANT * 0.25)));
            }
        }
    }

    private final Strafe strafe = new Strafe(this);
    private final AirBoost airBoost = new AirBoost(this);

    public SpeedIntave14(ModeGroup group) {
        super(group, "Intave14");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }
}
