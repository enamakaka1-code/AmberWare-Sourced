package amberware.modules.impl.movement.fly.modes.hypixel;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.LbPriority;
import amberware.lb.LbSequence;
import amberware.lb.LbTimer;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;

public class FlyHypixel extends Mode {
    private final SliderSettings timer = setting(new SliderSettings("Hypixel Timer",
            "Game speed while this mode is on.").range(0.1f, 1f).setValue(1f));

    private volatile boolean isFlying = false;

    private LbSequence loop;

    public FlyHypixel(ModeGroup group) {
        super(group, "Hypixel");
    }

    @Override
    public void enable() {
        loop = null;
    }

    @Override
    public void disable() {
        isFlying = false;
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (loop == null || loop.isDone()) loop = LbSequence.start(this, this::tick);
        LbTimer.request(timer.getValue(), LbPriority.IMPORTANT_FOR_USAGE_1, module, 1);
    }

    private void tick(LbSequence s) {
        FlyUtil.tickUntil(s, () -> isFlying);

        FlyUtil.setVelocityY(0.8);
        s.waitTicks(1);
        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), 1.9));
        FlyUtil.setVelocityY(1.0);
        s.waitTicks(1);
        mc.player.setVelocity(mc.player.getVelocity().multiply(1.05, 1.0, 1.05));
        s.waitTicks(19);
        FlyUtil.setVelocityY(mc.player.getVelocity().y + 0.42);

        FlyUtil.tickUntil(s, () -> mc.player.isOnGround());
        ((Fly) module).disableFly();
    }

    @EventHandler
    public void onPlayerMove(LbPlayerMoveEvent event) {
        event.setMovement(LbMove.withStrafe(event.getMovement()));
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.getPacket() instanceof ExplosionS2CPacket) {
            isFlying = true;
        }
    }
}
