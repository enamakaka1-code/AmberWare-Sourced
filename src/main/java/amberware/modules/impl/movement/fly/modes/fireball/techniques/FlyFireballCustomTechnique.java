package amberware.modules.impl.movement.fly.modes.fireball.techniques;

import amberware.events.api.EventHandler;
import amberware.events.api.types.EventType;
import amberware.events.impl.RotationUpdateEvent;
import amberware.lb.DirectionalInput;
import amberware.lb.LbRotations;
import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.impl.movement.fly.modes.fireball.FlyFireball;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.math.TaskPriority;
import net.minecraft.entity.MovementType;

public class FlyFireballCustomTechnique extends Mode {
    private final FlyFireball fireball;

    private final SliderSettings disableDelay = setting(new SliderSettings("Disable Delay",
            "Ticks after the throw before Fly turns off.").range(0, 20).setValue(10));
    private final SliderSettings throwDelay = setting(new SliderSettings("Throw Delay",
            "Ticks to wait before throwing.").range(0, 20).setValue(2));

    private final Jump jump = new Jump(this);
    private final YVelocity yVelocity = new YVelocity(this);

    private final BooleanSetting sprint = setting(new BooleanSetting("Custom Sprint",
            "Starts sprinting after the throw.").setValue(true));
    private final BooleanSetting stopMove = setting(new BooleanSetting("Custom Stop Move",
            "Stops your movement while Fly is on, so you don't fall off a bridge.").setValue(true));

    private final SliderSettings pitch = setting(new SliderSettings("Custom Pitch",
            "How far down you look when throwing.").range(0f, 90f).setValue(90f));
    private final BooleanSetting moveCorrection = setting(new BooleanSetting("Custom Move Correction",
            "Keeps your movement in line with the throwing rotation.").setValue(true));

    public volatile boolean canMove = true;

    public FlyFireballCustomTechnique(ModeGroup group, FlyFireball fireball) {
        super(group, "Custom");
        this.fireball = fireball;
    }

    private static final class Jump extends ToggleGroup {
        final SliderSettings delay = setting(new SliderSettings("Custom Jump Delay",
                "Ticks to wait before jumping.").range(0, 20).setValue(1));

        Jump(FlyFireballCustomTechnique mode) {
            super(mode.getModule(), mode, "Custom Jump", "Jumps before throwing.", true);
        }
    }

    private static final class YVelocity extends ToggleGroup {
        final SliderSettings velocity = setting(new SliderSettings("Y Velocity Value",
                "Vertical velocity to set after the throw.").range(-5f, 5f).setValue(0f));
        final SliderSettings delay = setting(new SliderSettings("Y Velocity Delay",
                "Ticks to wait before setting it.").range(0, 20).setValue(0));

        YVelocity(FlyFireballCustomTechnique mode) {
            super(mode.getModule(), mode, "Y Velocity", "Sets your vertical velocity after the throw.", true);
        }
    }

    @EventHandler
    public void onRotationUpdate(RotationUpdateEvent event) {
        if (event.getType() != EventType.PRE || mc.player == null) return;
        LbRotations.aim(module, mc.player.getYaw(), pitch.getValue(), moveCorrection.isValue(), TaskPriority.CRUCIAL_FOR_PLAYER_LIFE);
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (stopMove.isValue() && !canMove) {
            event.setDirectionalInput(DirectionalInput.BACKWARDS);
        }
    }

    @EventHandler
    public void onPlayerMove(LbPlayerMoveEvent event) {
        if (event.getType() != MovementType.SELF) return;
        LbSequence.start(this, this::sequence);
    }

    private void sequence(LbSequence s) {
        if (mc.player.isOnGround()) {
            if (jump.enabled()) {
                s.waitTicks(jump.delay.getInt());
                mc.player.jump();
            }

            s.waitTicks(throwDelay.getInt());

            fireball.throwFireball();

            if (sprint.isValue()) {
                mc.player.setSprinting(true);
            }
        }

        if (yVelocity.enabled()) {
            s.waitTicks(yVelocity.delay.getInt());
            FlyUtil.setVelocityY(yVelocity.velocity.getValue());
        }

        s.waitTicks(disableDelay.getInt());

        ((Fly) module).disableFly();
        canMove = true;
        fireball.wasTriggered = false;
    }
}
