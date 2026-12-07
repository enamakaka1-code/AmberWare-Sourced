package amberware.modules.impl.movement.fly.modes;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;

public class FlyVanilla extends Mode {
    private final SliderSettings glide = setting(new SliderSettings("Glide",
            "Vertical speed while you press neither jump nor sneak.").range(-1f, 1f).setValue(0f));
    private final BooleanSetting bypassVanillaCheck = setting(new BooleanSetting("Vanilla Bypass Check",
            "Drops you a tiny bit every 2 seconds so vanilla's fly kick doesn't trigger.").setValue(true));

    private final SliderSettings horizontalSpeed = setting(new SliderSettings("Vanilla Horizontal",
            "Horizontal speed.").range(0.1f, 10f).setValue(0.44f));
    private final SliderSettings verticalSpeed = setting(new SliderSettings("Vanilla Vertical",
            "Up/down speed.").range(0.1f, 10f).setValue(0.44f));

    private final SprintSpeed sprintSpeed = new SprintSpeed(this);

    private LbSequence loop;

    public FlyVanilla(ModeGroup group) {
        super(group, "Vanilla");
    }

    public static final class SprintSpeed extends ToggleGroup {
        final SliderSettings horizontalSpeed = setting(new SliderSettings("Vanilla Sprint Horizontal",
                "Horizontal speed while sprinting.").range(0.1f, 10f).setValue(1f));
        final SliderSettings verticalSpeed = setting(new SliderSettings("Vanilla Sprint Vertical",
                "Up/down speed while sprinting.").range(0.1f, 10f).setValue(1f));

        SprintSpeed(FlyVanilla mode) {
            super(mode.getModule(), mode, "Vanilla Sprint Speed", "Use other speeds while holding sprint.", true);
        }
    }

    @Override
    public void enable() {
        loop = null;
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (loop == null || loop.isDone()) loop = LbSequence.start(this, this::tick);
    }

    private void tick(LbSequence s) {
        boolean useSprintSpeed = mc.options.sprintKey.isPressed() && sprintSpeed.enabled();
        float hSpeed = useSprintSpeed ? sprintSpeed.horizontalSpeed.getValue() : horizontalSpeed.getValue();
        float vSpeed = useSprintSpeed ? sprintSpeed.verticalSpeed.getValue() : verticalSpeed.getValue();

        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), hSpeed));
        boolean jump = mc.options.jumpKey.isPressed();
        boolean sneak = mc.options.sneakKey.isPressed();
        if (jump && !sneak) {
            FlyUtil.setVelocityY(vSpeed);
        } else if (sneak && !jump) {
            FlyUtil.setVelocityY(-vSpeed);
        } else {
            FlyUtil.setVelocityY(glide.getValue());
        }

        if (bypassVanillaCheck.isValue() && mc.player.age % 40 == 0) {
            s.waitTicks(1);
            FlyUtil.setVelocityY(-0.04);
            s.waitTicks(1);
        }
    }
}
