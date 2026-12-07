package amberware.modules.impl.movement.fly.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.mixin.lb.fly.LbFlyVelocityPacketAccessor;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.util.math.Vec3d;

public class FlyExplosion extends Mode {
    private final SliderSettings vertical = setting(new SliderSettings("Explosion Vertical",
            "How much the upward knockback is multiplied.").range(0f, 10f).setValue(4f));
    private final SliderSettings startStrafe = setting(new SliderSettings("Start Strafe",
            "Strafe speed right after the knockback.").range(0.6f, 4f).setValue(1f));
    private final SliderSettings strafeDecrease = setting(new SliderSettings("Strafe Decrease",
            "How much the strafe speed drops each tick.").range(0.001f, 0.1f).setValue(0.005f));

    private float strafeSince = 0f;
    private volatile boolean strafeNextTick;

    public FlyExplosion(ModeGroup group) {
        super(group, "Explosion");
    }

    @Override
    public void enable() {
        strafeNextTick = false;
        getModule().chat("You need to be damaged by an explosion to fly.");
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (strafeNextTick) {
            strafeNextTick = false;
            strafeSince = startStrafe.getValue();
        }

        if (strafeSince > 0) {
            if (!mc.player.isOnGround()) {
                mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), strafeSince));
                strafeSince -= strafeDecrease.getValue();
            } else {
                strafeSince = 0f;
            }
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (event.isSend() || mc.player == null) return;

        if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket packet && packet.getEntityId() == mc.player.getId()) {
            Vec3d velocity = packet.getVelocity();
            ((LbFlyVelocityPacketAccessor) packet).amberware$flySetVelocity(new Vec3d(0.0, velocity.y * vertical.getValue(), 0.0));
            strafeNextTick = true;
        } else if (event.getPacket() instanceof ExplosionS2CPacket packet && packet.playerKnockback().isPresent()) {
            Vec3d knockback = packet.playerKnockback().get();
            knockback.x = 0.0;
            knockback.y *= vertical.getValue();
            knockback.z = 0.0;
            strafeNextTick = true;
        }
    }
}
