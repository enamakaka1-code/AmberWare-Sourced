package amberware.modules.impl.movement.fly.modes.verus;

import amberware.events.api.EventHandler;
import amberware.lb.LbMove;
import amberware.lb.LbNet;
import amberware.lb.LbPriority;
import amberware.lb.LbSequence;
import amberware.lb.LbTimer;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.impl.movement.fly.FlyUtil;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

public class FlyVerusB3896Damage extends Mode {
    private int flyTicks = 0;
    private boolean shouldStop = false;
    private boolean gotDamage = false;

    private LbSequence failLoop;

    public FlyVerusB3896Damage(ModeGroup group) {
        super(group, "VerusB3896Damage");
    }

    @Override
    public void enable() {
        failLoop = null;
        shouldStop = false;
        gotDamage = false;
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
        boolean collision = mc.player.horizontalCollision;
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, false, collision));
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y + 3.25, z, false, collision));
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, false, collision));
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, true, collision));
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (failLoop == null || failLoop.isDone()) failLoop = LbSequence.start(this, this::failTick);
        repeatable();
    }

    private void failTick(LbSequence s) {
        if (!gotDamage) {
            s.waitTicks(20);
            if (!gotDamage) {
                getModule().chat("Failed to self-damage");
                shouldStop = true;
            }
        }
    }

    private void repeatable() {
        if (mc.player.hurtTime > 0) {
            gotDamage = true;
        }

        if (!gotDamage) {
            return;
        }

        if (++flyTicks > 20 || shouldStop) {
            ((Fly) module).disableFly();
            return;
        }

        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), 9.95));
        FlyUtil.setVelocityY(0.0);
        LbTimer.request(0.1f, LbPriority.IMPORTANT_FOR_USAGE_2, module, 1);
    }

    @Override
    public void disable() {
        flyTicks = 0;
        if (mc.player != null) LbMove.stopXZVelocity();
    }
}
