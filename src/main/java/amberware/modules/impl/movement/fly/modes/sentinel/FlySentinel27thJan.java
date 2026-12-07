package amberware.modules.impl.movement.fly.modes.sentinel;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.SliderSettings;

public class FlySentinel27thJan extends Mode {
    private final SliderSettings minHorizontalSpeed = setting(new SliderSettings("Jan Min Horizontal Speed",
            "Lowest random horizontal speed.").range(0.1f, 1f).setValue(0.33f));
    private final SliderSettings maxHorizontalSpeed = setting(new SliderSettings("Jan Max Horizontal Speed",
            "Highest random horizontal speed.").range(0.1f, 1f).setValue(0.34f));

    private LbSequence loop;

    public FlySentinel27thJan(ModeGroup group) {
        super(group, "Sentinel27thJan");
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
        if (mc.player.isOnGround()) {
            return;
        }

        if (mc.player.isSneaking()) {
            FlyUtil.setVelocityY(-0.4);
        } else if (mc.player.input.playerInput.jump()) {
            FlyUtil.setVelocityY(0.42);
        } else {
            FlyUtil.setVelocityY(0.2);
        }
        float speed = FlyUtil.random(minHorizontalSpeed.getValue(), Math.max(minHorizontalSpeed.getValue(), maxHorizontalSpeed.getValue()));
        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), speed));

        s.waitTicks(6);
    }

    @EventHandler
    public void onPlayerMove(LbPlayerMoveEvent event) {
        event.setMovement(LbMove.withStrafe(event.getMovement()));
    }
}
