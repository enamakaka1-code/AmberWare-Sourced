package amberware.modules.impl.movement.fly.modes.specific;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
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
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.util.math.Vec3d;

public class FlyNcpClip extends Mode {
    private final SliderSettings speed = setting(new SliderSettings("Clip Speed",
            "Horizontal speed while flying.").range(2f, 10f).setValue(7.5f));
    private final SliderSettings additionalEntrySpeed = setting(new SliderSettings("Additional Entry",
            "Extra speed for the first jump.").range(0f, 2f).setValue(2f));
    private final SliderSettings timer = setting(new SliderSettings("Clip Timer",
            "Game speed while flying.").range(0.1f, 1f).setValue(0.4f));
    private final BooleanSetting strafe = setting(new BooleanSetting("Clip Strafe",
            "Steers your flight with your movement keys.").setValue(true));

    private final SliderSettings clipping = setting(new SliderSettings("Clipping",
            "How far the clip packet moves you up or down (0 = no clip).").range(-1f, 1f).setValue(-0.5f));
    private final BooleanSetting blink = setting(new BooleanSetting("Clip Blink",
            "Holds your movement packets during the flight.").setValue(false));
    private final BooleanSetting fallDamage = setting(new BooleanSetting("Fall Damage",
            "Waits for fall damage first.").setValue(false));

    private final SliderSettings maximumDistance = setting(new SliderSettings("Maximum Distance",
            "Turns Fly off once you are this far from the start.").range(0.1f, 500f).setValue(200f));

    private Vec3d startPosition = null;
    private volatile boolean damage = false;

    private volatile boolean shouldLag = false;

    private LbSequence loop;

    public FlyNcpClip(ModeGroup group) {
        super(group, "NcpClip");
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
        Vec3d startPos = startPosition;

        if (fallDamage.isValue()) {
            FlyUtil.tickUntil(s, () -> damage);
        }

        if (startPos == null) {
            startPosition = mc.player.getEntityPos();

            FlyUtil.tickUntil(s, this::collidesVertical);

            if (clipping.getValue() != 0f) {
                LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(mc.player.getX(), mc.player.getY() + clipping.getValue(),
                        mc.player.getZ(), false, mc.player.horizontalCollision));
                LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(mc.player.getX(), mc.player.getY(),
                        mc.player.getZ(), false, mc.player.horizontalCollision));
            }

            if (blink.isValue()) {
                shouldLag = true;
            }

            FlyUtil.tickUntil(s, () -> !collidesVertical());

            mc.player.jump();
            mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), speed.getValue() + additionalEntrySpeed.getValue()));

            FlyUtil.tickUntil(s, () -> !mc.player.isOnGround());

            mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), speed.getValue()));
        } else if (collidesBottomVertical()) {
            shouldLag = false;

            ((Fly) module).disableFly();
            return;
        } else if (startPos.distanceTo(mc.player.getEntityPos()) > maximumDistance.getValue()) {
            if (shouldLag) {
                LbBlink.cancel();
                shouldLag = false;
            }

            ((Fly) module).disableFly();

            LbChat.notify("Fly", "You have exceeded the maximum distance.");
            return;
        }

        if (strafe.isValue()) {
            mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity()));
        }

        LbTimer.request(timer.getValue(), LbPriority.IMPORTANT_FOR_USAGE_1, module, 1);
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (mc.player == null) return;
        if (event.isSend() && event.getPacket() instanceof PlayerMoveC2SPacket packet && mc.player.fallDistance > 5) {
            if (!damage && fallDamage.isValue()) {
                FlyUtil.setY(packet, FlyUtil.getRawY(packet) + 1);

                mc.player.fallDistance = 0.0;
            }
        }

        if (event.getPacket() instanceof EntityDamageS2CPacket packet && packet.entityId() == mc.player.getId()) {
            damage = true;
        }
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        if (blink.isValue() && shouldLag && event.isOutgoing()) {
            event.setAction(LbBlink.Action.QUEUE);
        }
    }

    @Override
    public void disable() {
        startPosition = null;
        damage = false;
        shouldLag = false;

        if (mc.player != null) mc.player.setVelocity(0.0, mc.player.getVelocity().y, 0.0);
    }

    private boolean collidesVertical() {
        return FlyUtil.collides(mc.player.getBoundingBox().offset(0.0, 0.5, 0.0));
    }

    private boolean collidesBottomVertical() {
        return FlyUtil.collides(mc.player.getBoundingBox().offset(0.0, -0.4, 0.0));
    }
}
