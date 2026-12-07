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
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;

import java.util.concurrent.ThreadLocalRandom;

public class FlyHypixelFlat extends Mode {
    private final SliderSettings timer = setting(new SliderSettings("Hypixel Flat Timer",
            "Game speed while gliding.").range(0.1f, 1f).setValue(1f));
    private final SliderSettings flySpeed = setting(new SliderSettings("Hypixel Flat Speed",
            "Horizontal boost speed.").range(0.8f, 2f).setValue(1.66f));

    private int flyTicks = 0;
    private volatile boolean isFlying = false;

    private LbSequence speedLoop;

    public FlyHypixelFlat(ModeGroup group) {
        super(group, "HypixelFlat");
    }

    @Override
    public void enable() {
        speedLoop = null;
    }

    @Override
    public void disable() {
        flyTicks = 0;
        isFlying = false;
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (speedLoop == null || speedLoop.isDone()) speedLoop = LbSequence.start(this, this::speedTick);
        velocityTick();
    }

    private void speedTick(LbSequence s) {
        FlyUtil.tickUntil(s, () -> isFlying);

        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), 0.8));
        s.waitTicks(1);
        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), flySpeed.getValue()));

        FlyUtil.tickUntil(s, () -> mc.player.isOnGround());
        ((Fly) module).disableFly();
    }

    private void velocityTick() {
        if (!isFlying) {
            return;
        }

        flyTicks++;
        if (flyTicks > 30) {
            return;
        }

        LbTimer.request(timer.getValue(), LbPriority.IMPORTANT_FOR_USAGE_1, module, 1);
        FlyUtil.setVelocityY(0.0314 + (ThreadLocalRandom.current().nextDouble() / 1000f));
        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), LbMove.horizontalSpeed()));
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.getPacket() instanceof ExplosionS2CPacket) {
            isFlying = true;
        }
    }
}
