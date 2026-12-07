package amberware.modules.impl.movement.speed.modes.watchdog;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.LbSequence;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedBHopBase;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;

public class SpeedHypixelBHop extends SpeedBHopBase {
    private static final double BASE_HORIZONTAL_MODIFIER = 0.0004;
    private static final double HORIZONTAL_SPEED_AMPLIFIER = 0.0007;
    private static final double VERTICAL_SPEED_AMPLIFIER = 0.0004;

    private static final double AT_LEAST = 0.281;
    private static final double BASH = 0.2857671997172534;
    private static final double SPEED_EFFECT_CONST = 0.008003278196411223;

    private final BooleanSetting horizontalAcceleration = setting(new BooleanSetting(n("Hypixel Horizontal Acceleration"), "Speeds you up a little in the air.")
            .setValue(true));
    private final BooleanSetting verticalAcceleration = setting(new BooleanSetting(n("Hypixel Vertical Acceleration"), "Falls a little faster at the start of the fall for extra speed.")
            .setValue(true));

    private volatile boolean wasFlagged = false;

    public SpeedHypixelBHop(ModeGroup group) {
        super(group, "HypixelBHop");
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        bhopInput(event);
    }

    @EventHandler
    public void onTick(LbGameTickEvent event) {
        var player = mc.player;
        if (player.isOnGround()) {
            player.setVelocity(LbMove.withStrafe(player.getVelocity()));
            return;
        }

        double horizontalMod = horizontalAcceleration.isValue()
                ? BASE_HORIZONTAL_MODIFIER + HORIZONTAL_SPEED_AMPLIFIER * SpeedUtil.speedAmplifier()
                : 0.0;

        double yMod = verticalAcceleration.isValue() && player.getVelocity().y < 0 && player.fallDistance < 1
                ? VERTICAL_SPEED_AMPLIFIER
                : 0.0;

        player.setVelocity(player.getVelocity().multiply(1.0 + horizontalMod, 1.0 + yMod, 1.0 + horizontalMod));
    }

    @EventHandler
    public void onJump(LbPlayerJumpEvent event) {
        double atLeast = !wasFlagged ? AT_LEAST + SPEED_EFFECT_CONST * SpeedUtil.speedAmplifier() : 0.0;
        mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), Math.max(LbMove.horizontalSpeed(), atLeast)));
    }

    @EventHandler(Priority.HIGH)
    public void onPacket(PacketEvent event) {
        if (event.isSend() || mc.player == null) return;

        if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket packet && packet.getEntityId() == mc.player.getId()) {
            double velocityX = packet.getVelocity().x;
            double velocityZ = packet.getVelocity().z;

            SpeedUtil.onGameThread(() -> {
                if (!isActive()) return;
                LbSequence.start(this, s -> {
                    s.waitTicks(1);
                    double speed = velocityX == 0.0 && velocityZ == 0.0 && SpeedUtil.isMovementYFallDamage(packet)
                            ? Math.max(LbMove.horizontalSpeed(), BASH * SpeedUtil.speedAmplifier())
                            : LbMove.horizontalSpeed();
                    mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), speed));
                });
            });
        } else if (event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            wasFlagged = true;
        }
    }

    @Override
    public void disable() {
        wasFlagged = false;
    }
}
