package amberware.modules.impl.movement.fly.modes.sentinel;

import amberware.events.api.EventHandler;
import amberware.lb.LbBlink;
import amberware.lb.LbChat;
import amberware.lb.LbMove;
import amberware.lb.LbNet;
import amberware.lb.LbPriority;
import amberware.lb.LbSequence;
import amberware.lb.LbTimer;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.Vec3d;

public class FlySentinel26thDec extends Mode {
    private final SliderSettings horizontalSpeed = setting(new SliderSettings("Dec Horizontal Speed",
            "Horizontal speed while flying.").range(0.1f, 10f).setValue(3.5f));
    private final SliderSettings verticalSpeed = setting(new SliderSettings("Dec Vertical Speed",
            "Up/down speed while flying.").range(0.1f, 5f).setValue(0.7f));
    private final SliderSettings ticks = setting(new SliderSettings("Dec Ticks",
            "How many ticks the flight lasts.").range(10, 50).setValue(20));
    private final SliderSettings timer = setting(new SliderSettings("Dec Timer",
            "Game speed while flying.").range(0.1f, 1f).setValue(0.5f));
    private final BooleanSetting nostalgia = setting(new BooleanSetting("Dec Nostalgia",
            "Teleports you up a bit when the boost starts.").setValue(false));

    private volatile boolean hasBeenHurt = false;
    private boolean hasBeenTeleported = false;

    private LbSequence loop;

    public FlySentinel26thDec(ModeGroup group) {
        super(group, "Sentinel26thDec");
    }

    @Override
    public void enable() {
        FlyUtil.setModuleState("Speed", false);

        hasBeenHurt = false;
        hasBeenTeleported = false;
        loop = null;

        getModule().chat("Fly only works through damage abuse. Wait a few seconds until you're ready to fly on a round start!");
    }

    @Override
    public void disable() {
        if (mc.player != null) LbMove.stopXZVelocity();

        LbTimer.request(1.0f, LbPriority.IMPORTANT_FOR_USAGE_1, module, 1);

        LbBlink.flush(snapshot -> true);
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (loop == null || loop.isDone()) loop = LbSequence.start(this, this::tick);
    }

    private void tick(LbSequence s) {
        if (!mc.player.isOnGround()) {
            ((Fly) module).disableFly();
            return;
        }

        boost();

        LbTimer.request(timer.getValue(), LbPriority.IMPORTANT_FOR_USAGE_1, module, ticks.getInt());
        s.waitTicks(ticks.getInt());

        ((Fly) module).disableFly();
        LbMove.stopXZVelocity();
    }

    @EventHandler
    public void onPlayerMove(LbPlayerMoveEvent event) {
        if (mc.player.hurtTime > 0 && !hasBeenHurt) {
            hasBeenHurt = true;
            mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), horizontalSpeed.getValue()));
            LbChat.notify("Fly", "You have been hurt, boosting..");

            if (!hasBeenTeleported && nostalgia.isValue()) {
                hasBeenTeleported = true;
                mc.player.setPosition(mc.player.getX(), mc.player.getY() + 0.42, mc.player.getZ());
            }
        }

        if (!hasBeenHurt) {
            return;
        }

        double y;
        if (mc.options.jumpKey.isPressed()) {
            y = verticalSpeed.getValue();
        } else if (mc.options.sneakKey.isPressed()) {
            y = -verticalSpeed.getValue();
        } else {
            y = 0.0;
        }
        Vec3d movement = event.getMovement();
        event.setMovement(LbMove.withStrafe(new Vec3d(movement.x, y, movement.z), horizontalSpeed.getValue()));
    }

    private void boost() {
        hasBeenHurt = false;

        double y = 4.0;
        double motionY = 0.0;
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        boolean collision = mc.player.horizontalCollision;

        while (y > 0) {
            LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(px, py + y, pz, y == 4.0, collision));

            y += motionY;

            motionY -= 0.08;
            motionY *= 0.98;
        }

        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(px, py, pz, true, collision));
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        if (!hasBeenHurt || mc.player == null || mc.player.isDead()) {
            return;
        }

        event.setAction(LbBlink.Action.QUEUE);
    }
}
