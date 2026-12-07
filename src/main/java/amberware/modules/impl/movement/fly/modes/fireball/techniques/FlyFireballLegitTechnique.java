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
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.impl.movement.fly.modes.fireball.FlyFireball;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.math.TaskPriority;
import net.minecraft.util.math.MathHelper;

public class FlyFireballLegitTechnique extends Mode {
    private final FlyFireball fireball;

    private final Jump jump = new Jump(this);

    private final BooleanSetting sprint = setting(new BooleanSetting("Legit Sprint",
            "Starts sprinting after the throw.").setValue(true));
    private final BooleanSetting stopMove = setting(new BooleanSetting("Legit Stop Move",
            "Stops your movement until the fireball is thrown, so you don't fall off a bridge.").setValue(true));

    private final SliderSettings pitch = setting(new SliderSettings("Legit Pitch",
            "How far down you look when throwing.").range(0f, 90f).setValue(90f));
    private final BooleanSetting backwards = setting(new BooleanSetting("Legit Backwards",
            "Looks behind you when throwing, so the knockback pushes you forwards.").setValue(true));
    private final BooleanSetting moveCorrection = setting(new BooleanSetting("Legit Move Correction",
            "Keeps your movement in line with the throwing rotation.").setValue(true));

    private volatile boolean canMove = true;
    private volatile boolean shouldJump = false;

    private LbSequence loop;

    public FlyFireballLegitTechnique(ModeGroup group, FlyFireball fireball) {
        super(group, "Legit");
        this.fireball = fireball;
    }

    private static final class Jump extends ToggleGroup {
        final SliderSettings delay = setting(new SliderSettings("Legit Jump Delay",
                "Ticks to wait after jumping before throwing.").range(0, 20).setValue(3));

        Jump(FlyFireballLegitTechnique mode) {
            super(mode.getModule(), mode, "Legit Jump", "Jumps before throwing.", true);
        }
    }

    @Override
    public void enable() {
        loop = null;
    }

    @EventHandler
    public void onRotationUpdate(RotationUpdateEvent event) {
        if (event.getType() != EventType.PRE || mc.player == null) return;
        float yaw = backwards.isValue() ? invertYaw(mc.player.getYaw()) : mc.player.getYaw();
        LbRotations.aim(module, yaw, pitch.getValue(), moveCorrection.isValue(), TaskPriority.CRUCIAL_FOR_PLAYER_LIFE);
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (stopMove.isValue() && !canMove) {
            event.setDirectionalInput(DirectionalInput.BACKWARDS);
        }

        if (shouldJump) {
            event.setJump(true);
            shouldJump = false;
        }
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (loop == null || loop.isDone()) loop = LbSequence.start(this, this::tick);
    }

    private void tick(LbSequence s) {
        if (!fireball.wasTriggered) return;
        canMove = !stopMove.isValue();

        if (jump.enabled()) {
            if (mc.player.isOnGround()) {
                shouldJump = true;
                FlyUtil.tickUntil(s, () -> !shouldJump);
            }
            s.waitTicks(jump.delay.getInt());
        }

        fireball.throwFireball();

        if (sprint.isValue()) {
            mc.player.setSprinting(true);
        }

        ((Fly) module).disableFly();
        canMove = true;
        fireball.wasTriggered = false;
    }

    private float invertYaw(float yaw) {
        return MathHelper.wrapDegrees(yaw + 180);
    }
}
